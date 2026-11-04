package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interpreta LRC normale ed Enhanced LRC ({@code <mm:ss.xx>} prima di ogni parola). */
public final class LrcParser {
    private static final Pattern LINE = Pattern.compile("^\\s*((?:\\[\\d+:\\d{1,2}(?:[.:]\\d{1,3})?])+)(.*)$");
    private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern WORD_TIME = Pattern.compile("<(\\d+):(\\d{1,2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern OFFSET = Pattern.compile("^\\s*\\[offset:\\s*([+-]?\\d+)\\s*]\\s*$", Pattern.CASE_INSENSITIVE);
    private static final long LAST_LINE_MS = 6000;
    private static final long MAX_LINE_MS = 12000;

    private record RawLine(long startMs, String text) {
    }

    private LrcParser() {
    }

    /** Vero se il testo ha tempi reali per parola e non solo per riga. */
    public static boolean hasWordTags(String lrc) {
        return lrc != null && WORD_TIME.matcher(lrc).find();
    }

    public static List<LyricLine> parse(String lrc, long durationMs) {
        List<LyricLine> result = new ArrayList<>();
        if (lrc == null || lrc.isBlank()) {
            return result;
        }

        long offsetMs = 0;
        List<RawLine> rawLines = new ArrayList<>();
        for (String line : lrc.split("\\r?\\n")) {
            Matcher offset = OFFSET.matcher(line);
            if (offset.matches()) {
                offsetMs = Long.parseLong(offset.group(1));
                continue;
            }
            Matcher matcher = LINE.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            Matcher time = TIME.matcher(matcher.group(1));
            while (time.find()) {
                rawLines.add(new RawLine(toMs(time.group(1), time.group(2), time.group(3)), matcher.group(2).trim()));
            }
        }
        rawLines.sort(Comparator.comparingLong(RawLine::startMs));

        for (int i = 0; i < rawLines.size(); i++) {
            RawLine raw = rawLines.get(i);
            if (raw.text().isEmpty()) {
                continue; // Una riga vuota segna solo la fine della precedente.
            }
            long start = raw.startMs() + offsetMs;
            long end;
            if (i + 1 < rawLines.size()) {
                end = Math.min(rawLines.get(i + 1).startMs() + offsetMs, start + MAX_LINE_MS);
            } else {
                end = start + LAST_LINE_MS;
                if (durationMs > start) {
                    end = Math.min(end, durationMs);
                }
            }
            List<LyricWord> words = parseWords(raw.text(), start, end, offsetMs);
            if (!words.isEmpty()) {
                result.add(new LyricLine(Math.max(0, start), end, words));
            }
        }
        return result;
    }

    private static List<LyricWord> parseWords(String text, long start, long end, long offsetMs) {
        Matcher tag = WORD_TIME.matcher(text);
        if (!tag.find()) {
            return WordTiming.estimate(text, start, end);
        }

        tag.reset();
        List<Long> times = new ArrayList<>();
        List<String> segments = new ArrayList<>();
        int previous = -1;
        while (tag.find()) {
            if (previous >= 0) {
                segments.add(text.substring(previous, tag.start()));
            }
            times.add(toMs(tag.group(1), tag.group(2), tag.group(3)) + offsetMs);
            previous = tag.end();
        }
        segments.add(text.substring(previous));

        List<LyricWord> words = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            String segment = segments.get(i).trim();
            long wordEnd = i + 1 < times.size() ? times.get(i + 1) : end;
            if (!segment.isEmpty()) {
                words.add(new LyricWord(segment, times.get(i), Math.max(times.get(i), wordEnd)));
            }
        }
        return words;
    }

    private static long toMs(String minutes, String seconds, String fraction) {
        long ms = Long.parseLong(minutes) * 60_000 + Long.parseLong(seconds) * 1000;
        if (fraction != null) {
            // ".5" = 500 ms, ".45" = 450 ms, ".123" = 123 ms.
            ms += Long.parseLong((fraction + "00").substring(0, 3));
        }
        return ms;
    }
}
