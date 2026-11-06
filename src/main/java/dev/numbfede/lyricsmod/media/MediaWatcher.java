package dev.numbfede.lyricsmod.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Legge il player con lo strumento del sistema: PowerShell su Windows, osascript su macOS. */
public final class MediaWatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final long RESTART_DELAY_MS = 5000;
    private static final long MAC_POLL_MS = 1000;
    private static final long MAC_TIMEOUT_SECONDS = 5;

    /**
     * {@code coverId} cambia quando lo script di Windows ha salvato una nuova copertina in {@link #coverFile};
     * {@code artworkUrl} è l'indirizzo della copertina che Spotify espone su macOS.
     */
    public record MediaState(boolean active, String title, String artist, String album, boolean playing,
                             long positionMs, long durationMs, long updatedAtMs, long coverId, String artworkUrl) {
        static final MediaState INACTIVE = new MediaState(false, "", "", "", false, 0, 0, 0, 0, "");
    }

    /** Copertina scritta dallo script di Windows accanto a sé stesso. */
    public Path coverFile() {
        return workDir.resolve("cover.img");
    }

    private final Path workDir;
    private final Consumer<MediaState> listener;
    private volatile Process process;

    public MediaWatcher(Path workDir, Consumer<MediaState> listener) {
        this.workDir = workDir;
        this.listener = listener;
    }

    public static boolean isSupported() {
        return isWindows() || isMac();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("windows");
    }

    private static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    public void start() {
        if (!isSupported()) {
            LOGGER.warn("Song detection is only available on Windows and macOS");
            return;
        }
        Thread thread = new Thread(this::run, "NumbfedesLyrics-Media");
        thread.setDaemon(true);
        thread.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Process current = process;
            if (current != null) {
                current.destroy();
            }
        }, "NumbfedesLyrics-MediaStop"));
    }

    private void run() {
        if (isMac()) {
            runMac();
            return;
        }
        while (!Thread.currentThread().isInterrupted()) {
            try {
                readUntilExit(extractScript("media.ps1"));
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Lettore multimediale interrotto: {}", e.toString());
            }
            listener.accept(MediaState.INACTIVE);
            try {
                Thread.sleep(RESTART_DELAY_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** osascript non resta aperto a scrivere sullo standard output: si interroga una volta al secondo. */
    private void runMac() {
        Path script;
        try {
            script = extractScript("media-mac.js");
        } catch (IOException e) {
            LOGGER.warn("Could not prepare song detection: {}", e.toString());
            return;
        }
        while (!Thread.currentThread().isInterrupted()) {
            try {
                MediaState state = pollMac(script);
                listener.accept(state == null ? MediaState.INACTIVE : state);
                Thread.sleep(MAC_POLL_MS);
            } catch (IOException e) {
                LOGGER.warn("Song detection failed: {}", e.toString());
                listener.accept(MediaState.INACTIVE);
                try {
                    Thread.sleep(RESTART_DELAY_MS);
                } catch (InterruptedException interrupted) {
                    return;
                }
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private MediaState pollMac(Path script) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(List.of("osascript", "-l", "JavaScript", script.toString()));
        builder.redirectError(workDir.resolve("media-error.log").toFile());
        Process started = builder.start();
        process = started;
        try {
            String output = new String(started.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (!started.waitFor(MAC_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                return MediaState.INACTIVE;
            }
            return output.isEmpty() ? MediaState.INACTIVE : parse(output);
        } finally {
            started.destroy();
        }
    }

    private Path extractScript(String name) throws IOException {
        Files.createDirectories(workDir);
        Path script = workDir.resolve(name);
        try (InputStream in = MediaWatcher.class.getResourceAsStream("/assets/numbfedelyrics/" + name)) {
            if (in == null) {
                throw new IOException(name + " mancante nel jar");
            }
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
        }
        return script;
    }

    private void readUntilExit(Path script) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(List.of(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-File", script.toString(), "-ParentPid", Long.toString(ProcessHandle.current().pid())));
        builder.redirectError(workDir.resolve("media-error.log").toFile());

        Process started = builder.start();
        process = started;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(started.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                MediaState state = parse(line);
                if (state != null) {
                    listener.accept(state);
                }
            }
        } finally {
            started.destroy();
        }
    }

    private static MediaState parse(String line) {
        try {
            JsonObject json = JsonParser.parseString(line).getAsJsonObject();
            if (!json.has("active") || !json.get("active").getAsBoolean()) {
                return MediaState.INACTIVE;
            }
            return new MediaState(true,
                    text(json, "title"), text(json, "artist"), text(json, "album"),
                    json.get("playing").getAsBoolean(),
                    json.get("positionMs").getAsLong(),
                    json.get("durationMs").getAsLong(),
                    // osascript legge la posizione nel momento della richiesta.
                    json.has("updatedAtMs") ? json.get("updatedAtMs").getAsLong() : System.currentTimeMillis(),
                    json.has("coverId") && !json.get("coverId").isJsonNull() ? json.get("coverId").getAsLong() : 0,
                    text(json, "artworkUrl"));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : "";
    }
}
