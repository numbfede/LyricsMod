package dev.numbfede.lyricsmod.core;

import java.util.List;

/** Tra i testi trovati sceglie il migliore: parola per parola batte riga per riga. */
public final class LyricsChooser {
    private static final long MAX_DURATION_DIFFERENCE_MS = 8000;
    private static final long MAX_END_OVERRUN_MS = 5000;

    /** {@code sourceDurationMs} è 0 se la fonte non dichiara una durata. */
    public record Option(String source, List<LyricLine> lines, boolean wordTimed, long sourceDurationMs) {
    }

    private LyricsChooser() {
    }

    /** A parità di qualità vince la prima opzione della lista. */
    public static Option choose(List<Option> options, long durationMs) {
        Option best = null;
        for (Option option : options) {
            if (!isUsable(option, durationMs)) {
                continue;
            }
            if (best == null || (option.wordTimed() && !best.wordTimed())) {
                best = option;
            }
        }
        return best;
    }

    /** Scarta versioni diverse del brano: un testo con altri tempi sarebbe fuori sincrono. */
    private static boolean isUsable(Option option, long durationMs) {
        if (option == null || option.lines().isEmpty()) {
            return false;
        }
        if (durationMs <= 0) {
            return true;
        }
        if (option.sourceDurationMs() > 0 && Math.abs(option.sourceDurationMs() - durationMs) > MAX_DURATION_DIFFERENCE_MS) {
            return false;
        }
        long lastLineStart = option.lines().get(option.lines().size() - 1).startMs();
        return lastLineStart <= durationMs + MAX_END_OVERRUN_MS;
    }
}
