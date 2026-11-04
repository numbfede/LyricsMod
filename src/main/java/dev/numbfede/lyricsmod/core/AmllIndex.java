package dev.numbfede.lyricsmod.core;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Cerca un brano nell'indice di AMLL TTML DB confrontando titolo e artista normalizzati. */
public final class AmllIndex {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NOT_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern ARTIST_LIST = Pattern.compile("\\s*(?:/|,|;|&|\\band\\b|\\bx\\b)\\s*", Pattern.CASE_INSENSITIVE);

    public record Entry(List<String> titles, List<String> artists, String file, String author) {
    }

    private final List<Entry> entries;

    /** Le voci sono in ordine cronologico: a parità di brano vince la revisione più recente. */
    public AmllIndex(List<Entry> entries) {
        this.entries = List.copyOf(entries);
    }

    public int size() {
        return entries.size();
    }

    public Entry find(String rawTitle, String rawArtist) {
        for (TrackQuery.Candidate candidate : TrackQuery.candidates(rawTitle, rawArtist)) {
            String title = normalize(candidate.track());
            String artist = normalize(candidate.artist());
            String firstArtist = normalize(TrackQuery.firstArtist(candidate.artist()));
            if (title.isEmpty() || artist.isEmpty()) {
                continue;
            }
            for (int i = entries.size() - 1; i >= 0; i--) {
                Entry entry = entries.get(i);
                if (matchesTitle(entry, title) && matchesArtist(entry, artist, firstArtist)) {
                    return entry;
                }
            }
        }
        return null;
    }

    private static boolean matchesTitle(Entry entry, String title) {
        for (String name : entry.titles()) {
            if (normalize(name).equals(title) || normalize(TrackQuery.mainTitle(name)).equals(title)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesArtist(Entry entry, String artist, String firstArtist) {
        for (String name : entry.artists()) {
            String normalized = normalize(name);
            if (normalized.equals(artist) || normalized.equals(firstArtist)) {
                return true;
            }
            for (String part : ARTIST_LIST.split(name)) {
                String normalizedPart = normalize(part);
                if (!normalizedPart.isEmpty() && (normalizedPart.equals(artist) || normalizedPart.equals(firstArtist))) {
                    return true;
                }
            }
        }
        return false;
    }

    static String normalize(String value) {
        String decomposed = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKD);
        String withoutMarks = MARKS.matcher(decomposed).replaceAll("");
        return NOT_ALPHANUMERIC.matcher(withoutMarks.toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
