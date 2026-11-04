package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.List;

/** Dato il tempo di riproduzione, indica riga corrente e parole già apparse. */
public final class LyricsTimeline {
    private static final long HOLD_AFTER_LINE_MS = 1200;
    private static final long WORD_POP_MS = 180;

    public record Frame(LyricLine line, LyricLine previous, int revealedWords, float activeWordProgress, float opacity, long positionMs) {
    }

    private final List<LyricLine> lines;

    public LyricsTimeline(List<LyricLine> lines) {
        this.lines = List.copyOf(lines);
    }

    public int size() {
        return lines.size();
    }

    /** Restituisce null quando non c'è nulla da mostrare (intro, assolo, fine brano). */
    public Frame at(long positionMs) {
        int index = indexAt(positionMs);
        if (index < 0) {
            return null;
        }
        LyricLine line = lines.get(index);
        long nextStart = index + 1 < lines.size() ? lines.get(index + 1).startMs() : Long.MAX_VALUE;
        long hideAt = Math.min(nextStart, line.endMs() + HOLD_AFTER_LINE_MS);
        if (positionMs >= hideAt) {
            return null;
        }

        int revealed = 0;
        float progress = 1f;
        List<LyricWord> words = line.words();
        for (LyricWord word : words) {
            if (positionMs < word.startMs()) {
                break;
            }
            revealed++;
            progress = Math.min(1f, (positionMs - word.startMs()) / (float) WORD_POP_MS);
        }

        float fadeOut = Math.min(1f, (hideAt - positionMs) / 300f);
        LyricLine previous = index > 0 && line.startMs() - lines.get(index - 1).endMs() < 2000 ? lines.get(index - 1) : null;
        return new Frame(line, previous, revealed, progress, fadeOut, positionMs);
    }

    private int indexAt(long positionMs) {
        int low = 0;
        int high = lines.size() - 1;
        int found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (lines.get(middle).startMs() <= positionMs) {
                found = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return found;
    }
}
