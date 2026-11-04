package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.ArrayList;
import java.util.List;

/** Stima i tempi delle parole quando la fonte fornisce solo i tempi della riga. */
final class WordTiming {
    private static final long MS_PER_CHARACTER = 95;
    private static final long MIN_SPAN_MS = 500;

    private WordTiming() {
    }

    static List<LyricWord> estimate(String text, long lineStartMs, long lineEndMs) {
        String[] tokens = text.trim().split("\\s+");
        List<LyricWord> words = new ArrayList<>();
        if (text.isBlank()) {
            return words;
        }

        long totalWeight = 0;
        for (String token : tokens) {
            totalWeight += token.length() + 1;
        }

        // In una riga seguita da una pausa le parole non vanno spalmate su tutto l'intervallo.
        long available = Math.max(1, lineEndMs - lineStartMs);
        long natural = Math.max(MIN_SPAN_MS, totalWeight * MS_PER_CHARACTER);
        long span = Math.min(available, natural);

        long consumed = 0;
        for (String token : tokens) {
            long weight = token.length() + 1;
            long start = lineStartMs + span * consumed / totalWeight;
            consumed += weight;
            long end = lineStartMs + span * consumed / totalWeight;
            words.add(new LyricWord(token, start, end));
        }
        return words;
    }
}
