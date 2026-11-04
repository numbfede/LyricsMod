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
import java.util.function.Consumer;

/** Avvia lo script PowerShell e inoltra lo stato del player. Solo Windows. */
public final class MediaWatcher {
    private static final Logger LOGGER = LoggerFactory.getLogger("lyricsmod");
    private static final long RESTART_DELAY_MS = 5000;

    public record MediaState(boolean active, String title, String artist, String album, boolean playing,
                             long positionMs, long durationMs, long updatedAtMs) {
        static final MediaState INACTIVE = new MediaState(false, "", "", "", false, 0, 0, 0);
    }

    private final Path workDir;
    private final Consumer<MediaState> listener;
    private volatile Process process;

    public MediaWatcher(Path workDir, Consumer<MediaState> listener) {
        this.workDir = workDir;
        this.listener = listener;
    }

    public static boolean isSupported() {
        return System.getProperty("os.name", "").toLowerCase().contains("windows");
    }

    public void start() {
        if (!isSupported()) {
            LOGGER.warn("Rilevamento della canzone disponibile solo su Windows");
            return;
        }
        Thread thread = new Thread(this::run, "LyricsMod-Media");
        thread.setDaemon(true);
        thread.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Process current = process;
            if (current != null) {
                current.destroy();
            }
        }, "LyricsMod-MediaStop"));
    }

    private void run() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                readUntilExit(extractScript());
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

    private Path extractScript() throws IOException {
        Files.createDirectories(workDir);
        Path script = workDir.resolve("media.ps1");
        try (InputStream in = MediaWatcher.class.getResourceAsStream("/assets/lyricsmod/media.ps1")) {
            if (in == null) {
                throw new IOException("media.ps1 mancante nel jar");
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
                    json.get("updatedAtMs").getAsLong());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String text(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : "";
    }
}
