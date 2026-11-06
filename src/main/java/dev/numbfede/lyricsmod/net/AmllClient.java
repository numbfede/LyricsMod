package dev.numbfede.lyricsmod.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.numbfede.lyricsmod.core.AmllIndex;
import dev.numbfede.lyricsmod.core.LyricsChooser;
import dev.numbfede.lyricsmod.core.TtmlParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Testi parola per parola da AMLL TTML DB. L'indice (circa 1,7 MB) viene scaricato al massimo
 * una volta al giorno e tenuto su disco, così la ricerca di un brano non usa la rete.
 */
public final class AmllClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final String BASE = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/refs/heads/main";
    private static final String USER_AGENT = "NumbfedesLyrics/1.7.0 (https://numbfede.com)";
    private static final long INDEX_MAX_AGE_MS = 24 * 60 * 60 * 1000L;
    private static final long INDEX_CHECK_INTERVAL_MS = 15 * 60 * 1000L;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final Path indexFile;
    private AmllIndex index;
    private long indexCheckedAt;

    public AmllClient(Path cacheDir) {
        this.indexFile = cacheDir.resolve("amll-index.jsonl");
    }

    /** Restituisce null se il brano non è nel database. */
    public LyricsChooser.Option fetch(String title, String artist) throws IOException, InterruptedException {
        AmllIndex current = index();
        if (current == null) {
            return null;
        }
        AmllIndex.Entry entry = current.find(title, artist);
        if (entry == null) {
            return null;
        }

        String encoded = URLEncoder.encode(entry.file(), StandardCharsets.UTF_8).replace("+", "%20");
        HttpResponse<String> response = get(BASE + "/raw-lyrics/" + encoded);
        if (response.statusCode() != 200) {
            return null;
        }
        TtmlParser.Parsed parsed = TtmlParser.parse(response.body());
        if (parsed.lines().isEmpty()) {
            return null;
        }
        String source = entry.author().isEmpty() ? "AMLL TTML DB" : "AMLL TTML DB, @" + entry.author();
        return new LyricsChooser.Option(source, parsed.lines(), true, parsed.durationMs());
    }

    private AmllIndex index() throws InterruptedException {
        long now = System.currentTimeMillis();
        if (index != null && now - indexCheckedAt < INDEX_CHECK_INTERVAL_MS) {
            return index;
        }
        indexCheckedAt = now;

        try {
            boolean fresh = Files.isRegularFile(indexFile)
                    && now - Files.getLastModifiedTime(indexFile).toMillis() < INDEX_MAX_AGE_MS;
            if (fresh && index != null) {
                return index;
            }
            if (!fresh) {
                download();
            }
        } catch (IOException | RuntimeException e) {
            // Senza rete si continua con la copia su disco, anche se vecchia.
            LOGGER.warn("Could not update the AMLL index: {}", e.toString());
        }

        try {
            if (Files.isRegularFile(indexFile)) {
                index = new AmllIndex(parseIndex(Files.readAllLines(indexFile, StandardCharsets.UTF_8)));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read the AMLL index: {}", e.toString());
        }
        return index;
    }

    private void download() throws IOException, InterruptedException {
        HttpResponse<String> response = get(BASE + "/metadata/raw-lyrics-index.jsonl");
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode());
        }
        Files.createDirectories(indexFile.getParent());
        Path temporary = indexFile.resolveSibling(indexFile.getFileName() + ".tmp");
        Files.writeString(temporary, response.body(), StandardCharsets.UTF_8);
        Files.move(temporary, indexFile, StandardCopyOption.REPLACE_EXISTING);
    }

    private static List<AmllIndex.Entry> parseIndex(List<String> jsonLines) {
        List<AmllIndex.Entry> entries = new ArrayList<>(jsonLines.size());
        for (String line : jsonLines) {
            if (line.isBlank()) {
                continue;
            }
            try {
                JsonObject object = JsonParser.parseString(line).getAsJsonObject();
                List<String> titles = List.of();
                List<String> artists = List.of();
                String author = "";
                for (JsonElement element : object.getAsJsonArray("metadata")) {
                    String key = element.getAsJsonArray().get(0).getAsString();
                    List<String> values = new ArrayList<>();
                    for (JsonElement value : element.getAsJsonArray().get(1).getAsJsonArray()) {
                        values.add(value.getAsString());
                    }
                    switch (key) {
                        case "musicName" -> titles = values;
                        case "artists" -> artists = values;
                        case "ttmlAuthorGithubLogin" -> author = values.isEmpty() ? "" : values.get(0);
                        default -> {
                        }
                    }
                }
                entries.add(new AmllIndex.Entry(titles, artists, object.get("rawLyricFile").getAsString(), author));
            } catch (RuntimeException e) {
                // Una riga malformata non deve invalidare tutto l'indice.
            }
        }
        return entries;
    }

    private HttpResponse<String> get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
