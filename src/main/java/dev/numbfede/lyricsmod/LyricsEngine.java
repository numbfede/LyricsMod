package dev.numbfede.lyricsmod;

import dev.numbfede.lyricsmod.core.LocalLyrics;
import dev.numbfede.lyricsmod.core.LrcParser;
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

    private static final Logger LOGGER = LoggerFactory.getLogger("lyricsmod");
    private static final int CACHE_SIZE = 64;
    private static final long SETTLE_MS = 800;
    private static final long DURATION_CHANGE_MS = 2000;
    private static final long PREVIEW_LOOP_MS = 9000;
    private static final long PREVIEW_ACTIVE_MS = 300;
    private static final LyricsTimeline PREVIEW = new LyricsTimeline(LrcParser.parse("""
            [00:00.40]<00:00.40>This <00:00.80>is <00:01.15>how <00:01.55>your <00:01.95>lyrics <00:02.60>will <00:03.00>look
            [00:04.40]<00:04.40>word <00:04.90>by <00:05.30>word <00:05.90>on <00:06.25>the <00:06.60>beat
            """, PREVIEW_LOOP_MS));

    private final LyricsConfig config;
    private final Path localLyricsDir;
    private final LrclibClient lrclib = new LrclibClient();
    private final AmllClient amll;
    private final ExecutorService fetcher = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "LyricsMod-Lyrics");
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
    private volatile String statusKey = "lyricsmod.status.no_song";
    private volatile String statusSource = "";
    private volatile boolean playing;
    private volatile PlaybackClock clock = new PlaybackClock();
    private volatile LyricsTimeline timeline;
    private volatile long previewRequestedAt;
    private volatile MediaState latestState;
    private volatile boolean searching;
    private volatile long searchedDurationMs;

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
            statusKey = "lyricsmod.status.no_song";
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
        statusKey = "lyricsmod.status.searching";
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
                statusKey = "lyricsmod.status.local";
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
                    statusKey = "lyricsmod.status.error";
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
            statusKey = option.wordTimed() ? "lyricsmod.status.found_word" : "lyricsmod.status.found_line";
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
            case NOT_SYNCED -> "lyricsmod.status.not_synced";
            case INSTRUMENTAL -> "lyricsmod.status.instrumental";
            default -> "lyricsmod.status.not_found";
        });
    }

    /** Chiamato dal menu a ogni frame: finché è aperto e non c'è un testo, si vede l'anteprima. */
    public void requestPreview() {
        previewRequestedAt = System.currentTimeMillis();
    }

    public LyricsTimeline.Frame frame() {
        long now = System.currentTimeMillis();
        LyricsTimeline current = timeline;
        if (current != null && playing) {
            LyricsTimeline.Frame frame = current.at(clock.positionAt(now) + config.offsetMs);
            if (frame != null) {
                return frame;
            }
        }
        if (now - previewRequestedAt < PREVIEW_ACTIVE_MS) {
            return PREVIEW.at(now % PREVIEW_LOOP_MS);
        }
        return null;
    }

    public Component statusLine() {
        String key = statusKey;
        Component status = key.startsWith("lyricsmod.status.found_")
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
