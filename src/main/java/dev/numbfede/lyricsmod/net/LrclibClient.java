package dev.numbfede.lyricsmod.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.numbfede.lyricsmod.core.LrcParser;
import dev.numbfede.lyricsmod.core.LyricLine;
import dev.numbfede.lyricsmod.core.LyricsfileParser;
import dev.numbfede.lyricsmod.core.TrackQuery;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.ThreadLocalRandom;

/** Cerca i testi sincronizzati su LRCLIB rispettando i limiti del servizio. */
public final class LrclibClient {
    private static final String BASE = "https://lrclib.net/api";
    private static final String USER_AGENT = "NumbfedesLyrics/1.7.0 (https://numbfede.com)";
    private static final int MAX_RATE_LIMIT_RETRIES = 2;
    private static final double FIELD_SEARCH_TOLERANCE_S = 5;
    private static final double FREE_SEARCH_TOLERANCE_S = 8;
    private static final double LAST_RESORT_TOLERANCE_S = 20;

    public enum Status { FOUND, NOT_FOUND, NOT_SYNCED, INSTRUMENTAL }

    public record Result(Status status, List<LyricLine> lines, boolean wordTimed) {
        static final Result NOT_FOUND = new Result(Status.NOT_FOUND, List.of(), false);
        static final Result NOT_SYNCED = new Result(Status.NOT_SYNCED, List.of(), false);
        static final Result INSTRUMENTAL = new Result(Status.INSTRUMENTAL, List.of(), false);
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    public Result fetch(String rawTitle, String rawArtist, String album, long durationMs)
            throws IOException, InterruptedException {
        boolean sawUnsynced = false;
        boolean sawInstrumental = false;
        JsonArray firstFieldResults = null;

        for (TrackQuery.Candidate candidate : TrackQuery.candidates(rawTitle, rawArtist)) {
            StringJoiner query = new StringJoiner("&");
            query.add("track_name=" + encode(candidate.track()));
            query.add("artist_name=" + encode(candidate.artist()));
            if (album != null && !album.isBlank()) {
                query.add("album_name=" + encode(album));
            }
            if (durationMs >= 1000 && durationMs <= 3_600_000) {
                query.add("duration=" + Math.round(durationMs / 1000.0));
            }

            HttpResponse<String> exact = get("/get?" + query);
            if (exact.statusCode() == 200) {
                Result result = fromRecord(JsonParser.parseString(exact.body()).getAsJsonObject(), durationMs);
                if (result.status() == Status.FOUND) {
                    return result;
                }
                sawUnsynced |= result.status() == Status.NOT_SYNCED;
                sawInstrumental |= result.status() == Status.INSTRUMENTAL;
            }

            HttpResponse<String> search = get("/search?track_name=" + encode(candidate.track())
                    + "&artist_name=" + encode(candidate.artist()));
            if (search.statusCode() == 200) {
                JsonArray records = JsonParser.parseString(search.body()).getAsJsonArray();
                if (firstFieldResults == null) {
                    firstFieldResults = records;
                }
                Result result = bestOf(records, durationMs, FIELD_SEARCH_TOLERANCE_S);
                if (result.status() == Status.FOUND) {
                    return result;
                }
                sawUnsynced |= result.status() == Status.NOT_SYNCED;
                sawInstrumental |= result.status() == Status.INSTRUMENTAL;
            }
        }

        String freeText = TrackQuery.freeText(rawTitle, rawArtist);
        if (!freeText.isEmpty()) {
            HttpResponse<String> search = get("/search?q=" + encode(freeText));
            if (search.statusCode() == 200) {
                Result result = bestOf(JsonParser.parseString(search.body()).getAsJsonArray(), durationMs, FREE_SEARCH_TOLERANCE_S);
                if (result.status() == Status.FOUND) {
                    return result;
                }
                sawUnsynced |= result.status() == Status.NOT_SYNCED;
                sawInstrumental |= result.status() == Status.INSTRUMENTAL;
            }
        }

        // Stesso titolo e artista ma versione di durata diversa: meglio un testo da regolare che nessun testo.
        if (firstFieldResults != null) {
            Result lastResort = bestOf(firstFieldResults, durationMs, LAST_RESORT_TOLERANCE_S);
            if (lastResort.status() == Status.FOUND) {
                return lastResort;
            }
        }

        if (sawInstrumental) {
            return Result.INSTRUMENTAL;
        }
        return sawUnsynced ? Result.NOT_SYNCED : Result.NOT_FOUND;
    }

    private Result bestOf(JsonArray records, long durationMs, double toleranceSeconds) {
        JsonObject best = null;
        double bestDifference = Double.MAX_VALUE;
        boolean sawUnsynced = false;
        boolean sawInstrumental = false;

        for (JsonElement element : records) {
            JsonObject record = element.getAsJsonObject();
            if (bool(record, "instrumental")) {
                sawInstrumental = true;
                continue;
            }
            if (string(record, "syncedLyrics").isBlank() && !hasWordSync(record)) {
                sawUnsynced |= !string(record, "plainLyrics").isBlank();
                continue;
            }
            double difference = durationMs > 0 && record.has("duration") && !record.get("duration").isJsonNull()
                    ? Math.abs(record.get("duration").getAsDouble() - durationMs / 1000.0)
                    : 0;
            // Un brano con durata molto diversa è un'altra versione: il testo non sarebbe a tempo.
            if (difference < bestDifference && (durationMs <= 0 || difference <= toleranceSeconds)) {
                best = record;
                bestDifference = difference;
            }
        }

        if (best != null) {
            return fromRecord(best, durationMs);
        }
        if (sawUnsynced) {
            return Result.NOT_SYNCED;
        }
        return sawInstrumental ? Result.INSTRUMENTAL : Result.NOT_FOUND;
    }

    private Result fromRecord(JsonObject record, long durationMs) {
        if (bool(record, "instrumental")) {
            return Result.INSTRUMENTAL;
        }
        if (hasWordSync(record)) {
            List<LyricLine> lines = LyricsfileParser.parse(string(record, "lyricsfile"));
            if (!lines.isEmpty()) {
                return new Result(Status.FOUND, lines, true);
            }
        }
        String synced = string(record, "syncedLyrics");
        List<LyricLine> lines = LrcParser.parse(synced, durationMs);
        if (!lines.isEmpty()) {
            return new Result(Status.FOUND, lines, LrcParser.hasWordTags(synced));
        }
        return string(record, "plainLyrics").isBlank() ? Result.NOT_FOUND : Result.NOT_SYNCED;
    }

    private static boolean hasWordSync(JsonObject record) {
        return bool(record, "hasWordSync") && !string(record, "lyricsfile").isBlank();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", USER_AGENT)
                .GET()
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        for (int attempt = 0; response.statusCode() == 429 && attempt < MAX_RATE_LIMIT_RETRIES; attempt++) {
            long waitSeconds = response.headers().firstValue("Retry-After").map(LrclibClient::parseSeconds).orElse(5L);
            double jitter = 1 + ThreadLocalRandom.current().nextDouble(0.3);
            Thread.sleep((long) (waitSeconds * 1000 * jitter));
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        }
        return response;
    }

    private static long parseSeconds(String value) {
        try {
            return Math.max(1, Long.parseLong(value.strip()));
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element == null || element.isJsonNull() ? "" : element.getAsString();
    }

    private static boolean bool(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && !element.isJsonNull() && element.getAsBoolean();
    }
}
