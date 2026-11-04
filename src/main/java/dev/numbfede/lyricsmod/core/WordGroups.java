package dev.numbfede.lyricsmod.core;

/** Divide una riga lunga in gruppi di parole, così a schermo non ce ne sono mai troppe. */
public final class WordGroups {
    public record Group(int from, int to) {
    }

    private WordGroups() {
    }

    /** Gruppo della parola appena apparsa. I gruppi hanno dimensioni simili: 8 parole con massimo 7 diventano 4 + 4. */
    public static Group current(int wordCount, int revealedWords, int maxWords) {
        if (wordCount <= 0) {
            return new Group(0, 0);
        }
        int limit = Math.max(1, maxWords);
        int groups = (int) Math.ceil(wordCount / (double) limit);
        int size = (int) Math.ceil(wordCount / (double) groups);
        int word = Math.max(0, Math.min(wordCount, revealedWords) - 1);
        int from = word / size * size;
        return new Group(from, Math.min(wordCount, from + size));
    }
}
