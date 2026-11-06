package dev.numbfede.lyricsmod;

import dev.numbfede.lyricsmod.core.DemoSong;
import dev.numbfede.lyricsmod.core.LocalLyrics;
import dev.numbfede.lyricsmod.core.LyricsChooser;
import dev.numbfede.lyricsmod.core.LyricLine;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import dev.numbfede.lyricsmod.core.PlaybackClock;
import dev.numbfede.lyricsmod.media.MediaWatcher.MediaState;
import dev.numbfede.lyricsmod.net.AmllClient;
import dev.numbfede.lyricsmod.net.LrclibClient;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Collega player, testi e orologio. Il thread di rendering legge solo {@link #frame}. */
public final class LyricsEngine {
    /** Testo scelto, oppure l'esito da mostrare se nessuna fonte ne ha uno. */
    private record Resolved(LyricsChooser.Option option, String missingStatusKey) {
    }

    /** Cosa mostra il riquadro "in riproduzione". */
    public record NowPlaying(String title, String artist, boolean playing, long positionMs, long durationMs, boolean demo) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final int CACHE_SIZE = 64;
    private static final long SETTLE_MS = 800;
    private static final long DURATION_CHANGE_MS = 2000;
    private static final long PREVIEW_ACTIVE_MS = 300;
    private static final LyricsTimeline DEMO = new LyricsTimeline(DemoSong.lines());

    private final LyricsConfig config;
    private final Path localLyricsDir;
    private final LrclibClient lrclib = new LrclibClient();
    private final AmllClient amll;
    private final ExecutorService fetcher = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "NumbfedesLyrics-Lyrics");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, Resolved> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Resolved> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private volatile String trackKey = "";
    private volatile String trackLabel = "";
    private volatile String statusKey = "numbfedelyrics.status.no_song";
    private volatile String statusSource = "";
    private volatile boolean playing;
    private volatile PlaybackClock clock = new PlaybackClock();
    private volatile LyricsTimeline timeline;
    private volatile long previewRequestedAt;
    private volatile MediaState latestState;
    private volatile boolean searching;
    private volatile long searchedDurationMs;
    private volatile long demoStartedAt = -1;

    public LyricsEngine(LyricsConfig config, Path dataDir) {
        this.config = config;
        this.localLyricsDir = dataDir.resolve("lyrics");
        this.amll = new AmllClient(dataDir.resolve("cache"));
        try {
            Files.createDirectories(localLyricsDir);
        } catch (IOException e) {
            LOGGER.warn("Could not create the local lyrics folder: {}", e.toString());
        }
    }

    public void onMedia(MediaState state) {
        latestState = state;
        if (!state.active() || state.title().isBlank()) {
            trackKey = "";
            trackLabel = "";
            timeline = null;
            playing = false;
            statusKey = "numbfedelyrics.status.no_song";
            return;
        }

        String key = (state.title() + "\n" + state.artist()).toLowerCase(Locale.ROOT);
        if (!key.equals(trackKey)) {
            trackKey = key;
            trackLabel = state.artist().isBlank() ? state.title() : state.artist() + " - " + state.title();
            clock = new PlaybackClock();
            timeline = null;
            requestLyrics(key);
        } else if (timeline == null && !searching && Math.abs(state.durationMs() - searchedDurationMs) > DURATION_CHANGE_MS) {
            // Il player ha aggiornato la durata dopo il titolo: la ricerca fatta prima non era valida.
            synchronized (cache) {
                cache.remove(key);
            }
            requestLyrics(key);
        }
        playing = state.playing();
        clock.update(state.positionMs(), state.durationMs(), state.updatedAtMs(), state.playing(), System.currentTimeMillis());
    }

    public void reload() {
        String key = trackKey;
        if (!key.isEmpty()) {
            synchronized (cache) {
                cache.remove(key);
            }
            trackKey = "";
        }
    }

    private void requestLyrics(String key) {
        statusKey = "numbfedelyrics.status.searching";
        searching = true;
        fetcher.execute(() -> {
            try {
                search(key);
            } finally {
                if (key.equals(trackKey)) {
                    searching = false;
                }
            }
        });
    }

    private void search(String key) {
        // Al cambio brano titolo e durata non arrivano insieme: si aspetta che il player si assesti.
        try {
            Thread.sleep(SETTLE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        MediaState state = latestState;
        if (!key.equals(trackKey) || state == null) {
            return; // Il brano è già cambiato.
        }
        searchedDurationMs = state.durationMs();
        try {
            List<LyricLine> local = LocalLyrics.find(localLyricsDir, state.title(), state.artist(), state.durationMs());
            if (!local.isEmpty()) {
                timeline = new LyricsTimeline(local);
                statusKey = "numbfedelyrics.status.local";
                return;
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read the local lyrics: {}", e.toString());
        }

        Resolved resolved;
        synchronized (cache) {
            resolved = cache.get(key);
        }
        if (resolved == null) {
            try {
                resolved = resolve(state);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            if (resolved == null) {
                if (key.equals(trackKey)) {
                    statusKey = "numbfedelyrics.status.error";
                }
                return;
            }
            synchronized (cache) {
                cache.put(key, resolved);
            }
        }
        if (!key.equals(trackKey)) {
            return;
        }
        LyricsChooser.Option option = resolved.option();
        if (option != null) {
            timeline = new LyricsTimeline(option.lines());
            statusSource = option.source();
            statusKey = option.wordTimed() ? "numbfedelyrics.status.found_word" : "numbfedelyrics.status.found_line";
        } else {
            statusKey = resolved.missingStatusKey();
        }
        LOGGER.info("Lyrics for {}: {}", trackLabel + " (" + state.durationMs() + " ms)",
                option != null ? option.source() + ", " + option.lines().size() + " lines, wordTimed=" + option.wordTimed() : statusKey);
    }

    /** Interroga tutte le fonti e tiene il risultato migliore. Null se sono fallite per errori di rete. */
    private Resolved resolve(MediaState state) throws InterruptedException {
        LyricsChooser.Option fromAmll = null;
        boolean amllFailed = false;
        try {
            fromAmll = amll.fetch(state.title(), state.artist());
        } catch (IOException | RuntimeException e) {
            amllFailed = true;
            LOGGER.warn("AMLL search failed: {}", e.toString());
        }

        LrclibClient.Result fromLrclib = null;
        try {
            fromLrclib = lrclib.fetch(state.title(), state.artist(), state.album(), state.durationMs());
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("LRCLIB search failed: {}", e.toString());
        }

        LyricsChooser.Option lrclibOption = fromLrclib != null && fromLrclib.status() == LrclibClient.Status.FOUND
                ? new LyricsChooser.Option("LRCLIB", fromLrclib.lines(), fromLrclib.wordTimed(), 0)
                : null;
        List<LyricsChooser.Option> options = new ArrayList<>();
        if (fromAmll != null) {
            options.add(fromAmll);
        }
        if (lrclibOption != null) {
            options.add(lrclibOption);
        }
        LyricsChooser.Option best = LyricsChooser.choose(options, state.durationMs());
        if (best != null) {
            return new Resolved(best, null);
        }
        if (fromLrclib == null || amllFailed) {
            return null; // Un errore non è un "testo non trovato": non va messo in cache.
        }
        return new Resolved(null, switch (fromLrclib.status()) {
            case NOT_SYNCED -> "numbfedelyrics.status.not_synced";
            case INSTRUMENTAL -> "numbfedelyrics.status.instrumental";
            default -> "numbfedelyrics.status.not_found";
        });
    }

    /** Chiamato dal menu a ogni frame: finché è aperto e non c'è un testo, si vede l'anteprima. */
    public void requestPreview() {
        previewRequestedAt = System.currentTimeMillis();
    }

    /** Fa partire il brano dimostrativo, che ha la precedenza su tutto finché non finisce. */
    public void startDemo() {
        demoStartedAt = System.currentTimeMillis();
    }

    public void stopDemo() {
        demoStartedAt = -1;
    }

    public boolean demoActive() {
        long started = demoStartedAt;
        return started >= 0 && System.currentTimeMillis() - started < DemoSong.DURATION_MS;
    }

    /** Il menu è aperto: i riquadri vanno mostrati anche senza un brano, per poterli sistemare. */
    public boolean previewActive() {
        return System.currentTimeMillis() - previewRequestedAt < PREVIEW_ACTIVE_MS;
    }

    /** Null se non c'è niente in riproduzione. */
    public NowPlaying nowPlaying() {
        long now = System.currentTimeMillis();
        if (demoActive()) {
            return new NowPlaying(DemoSong.TITLE, DemoSong.ARTIST, true, now - demoStartedAt, DemoSong.DURATION_MS, true);
        }
        MediaState state = latestState;
        if (state == null || !state.active() || state.title().isBlank()) {
            return null;
        }
        long position = Math.min(clock.positionAt(now), Math.max(0, state.durationMs()));
        return new NowPlaying(state.title(), state.artist(), state.playing(), position, state.durationMs(), false);
    }

    public LyricsTimeline.Frame frame() {
        long now = System.currentTimeMillis();
        if (demoActive()) {
            LyricsTimeline.Frame demo = DEMO.at(now - demoStartedAt);
            if (demo != null) {
                return demo;
            }
            return null;
        }
        LyricsTimeline current = timeline;
        if (current != null && playing) {
            LyricsTimeline.Frame frame = current.at(clock.positionAt(now) + config.offsetMs);
            if (frame != null) {
                return frame;
            }
        }
        if (now - previewRequestedAt < PREVIEW_ACTIVE_MS) {
            // Nel menu, senza un testo vero, gira il brano dimostrativo.
            return DEMO.at(now % DemoSong.DURATION_MS);
        }
        return null;
    }

    public Component statusLine() {
        if (demoActive()) {
            return Component.translatable("numbfedelyrics.status.demo");
        }
        String key = statusKey;
        Component status = key.startsWith("numbfedelyrics.status.found_")
                ? Component.translatable(key, statusSource)
                : Component.translatable(key);
        return trackLabel.isEmpty() ? status : Component.literal(trackLabel + " | ").append(status);
    }

    /** Stato della riproduzione per {@code /lyrics debug}. */
    public String debugLine() {
        LyricsTimeline current = timeline;
        long position = clock.positionAt(System.currentTimeMillis()) + config.offsetMs;
        LyricsTimeline.Frame frame = current == null ? null : current.at(position);
        return "playing=" + playing + " lines=" + (current == null ? 0 : current.size())
                + " positionMs=" + position + " inLine=" + (frame != null)
                + " words=" + (frame == null ? 0 : frame.revealedWords()) + " status=" + statusKey;
    }

    public Path localLyricsDir() {
        return localLyricsDir;
    }
}
