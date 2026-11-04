package dev.numbfede.lyricsmod.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Testi personali: un file "Artista - Titolo.lrc" o "Titolo.lrc" ha la precedenza su LRCLIB. */
public final class LocalLyrics {
    private LocalLyrics() {
    }

    public static List<LyricLine> find(Path directory, String title, String artist, long durationMs) throws IOException {
        for (String name : fileNames(title, artist)) {
            Path file = directory.resolve(name);
            if (Files.isRegularFile(file)) {
                return LrcParser.parse(Files.readString(file, StandardCharsets.UTF_8), durationMs);
            }
        }
        return List.of();
    }

    static List<String> fileNames(String title, String artist) {
        String cleanTitle = sanitize(TrackQuery.cleanTitle(title));
        String cleanArtist = sanitize(TrackQuery.cleanArtist(artist));
        if (cleanArtist.isEmpty()) {
            return List.of(cleanTitle + ".lrc");
        }
        return List.of(cleanArtist + " - " + cleanTitle + ".lrc", cleanTitle + ".lrc");
    }

    private static String sanitize(String value) {
        return value.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "").strip();
    }
}
