package dev.numbfede.lyricsmod.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Pulisce i metadati dei player, in particolare quelli sporchi dei video nel browser. */
public final class TrackQuery {
    private static final Pattern NOISE = Pattern.compile(
            "\\s*[(\\[][^)\\]]*(official|video|lyric|audio|visuali[sz]er|\\bhd\\b|\\b4k\\b|remaster)[^)\\]]*[)\\]]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FEATURING = Pattern.compile(
            "\\s*(?:[(\\[]\\s*(?:feat\\.?|ft\\.?|featuring|with)\\b[^)\\]]*[)\\]]|\\s(?:feat\\.?|ft\\.?|featuring)\\s.*$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CHANNEL_SUFFIX = Pattern.compile("\\s*(- Topic|VEVO)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARTIST_SEPARATOR = Pattern.compile("\\s*(?:,|;|&|\\bx\\b|\\bfeat\\.?|\\bft\\.?)\\s*", Pattern.CASE_INSENSITIVE);

    public record Candidate(String track, String artist) {
    }

    private TrackQuery() {
    }

    public static String cleanTitle(String title) {
        return NOISE.matcher(title == null ? "" : title).replaceAll("").strip();
    }

    public static String cleanArtist(String artist) {
        return CHANNEL_SUFFIX.matcher(artist == null ? "" : artist).replaceAll("").strip();
    }

    /** Titolo senza rumore e senza featuring. */
    public static String mainTitle(String title) {
        return FEATURING.matcher(cleanTitle(title)).replaceAll("").strip();
    }

    /** Primo artista di un elenco come "A, B" o "A feat. B". */
    public static String firstArtist(String artist) {
        String[] parts = ARTIST_SEPARATOR.split(cleanArtist(artist), 2);
        return parts.length == 0 ? "" : parts[0].strip();
    }

    /** Dal più preciso al più largo: metadati originali, senza featuring, poi "Artista - Titolo" dal titolo. */
    public static List<Candidate> candidates(String rawTitle, String rawArtist) {
        String title = cleanTitle(rawTitle);
        String artist = cleanArtist(rawArtist);
        String mainTitle = mainTitle(title);
        String mainArtist = firstArtist(rawArtist);
        Set<Candidate> candidates = new LinkedHashSet<>();

        if (!title.isEmpty() && !artist.isEmpty()) {
            candidates.add(new Candidate(title, artist));
        }
        if (!mainTitle.isEmpty() && !mainArtist.isEmpty()) {
            candidates.add(new Candidate(mainTitle, mainArtist));
        }
        int separator = mainTitle.indexOf(" - ");
        if (separator > 0 && separator + 3 < mainTitle.length()) {
            candidates.add(new Candidate(mainTitle.substring(separator + 3).strip(), mainTitle.substring(0, separator).strip()));
        }
        return new ArrayList<>(candidates);
    }

    /** Ricerca libera, ultimo tentativo quando i campi esatti non danno risultati. */
    public static String freeText(String rawTitle, String rawArtist) {
        String mainTitle = mainTitle(rawTitle);
        return (mainTitle + " " + firstArtist(rawArtist)).strip();
    }
}
