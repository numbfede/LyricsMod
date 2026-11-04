package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.ArrayList;
import java.util.List;

/**
 * Lettore minimo per il blocco {@code lines} del formato Lyricsfile (YAML, bozza 1.0).
 * Il formato può cambiare: con un documento inatteso restituisce una lista vuota
 * e il chiamante ripiega su syncedLyrics.
 */
public final class LyricsfileParser {
    private static final class LineBuilder {
        String text = "";
        long start = -1;
        long end = -1;
        final List<WordBuilder> words = new ArrayList<>();
    }

    private static final class WordBuilder {
        String text = "";
        long start = -1;
        long end = -1;
    }

    private LyricsfileParser() {
    }

    public static List<LyricLine> parse(String yaml) {
        if (yaml == null || yaml.isBlank()) {
            return List.of();
        }
        try {
            return build(read(yaml));
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private static List<LineBuilder> read(String yaml) {
        List<LineBuilder> lines = new ArrayList<>();
        boolean inLines = false;
        int lineIndent = -1;
        int wordIndent = -1;
        LineBuilder line = null;
        WordBuilder word = null;

        for (String raw : yaml.split("\\r?\\n")) {
            if (raw.isBlank() || raw.stripLeading().startsWith("#")) {
                continue;
            }
            int indent = raw.length() - raw.stripLeading().length();
            String content = raw.strip();

            if (!inLines) {
                if (indent == 0 && content.equals("lines:")) {
                    inLines = true;
                }
                continue;
            }
            if (indent == 0 && !content.startsWith("-")) {
                break; // Fine del blocco lines.
            }

            boolean item = content.startsWith("- ");
            if (item) {
                content = content.substring(2).strip();
                if (lineIndent < 0) {
                    lineIndent = indent;
                }
                if (indent == lineIndent) {
                    line = new LineBuilder();
                    lines.add(line);
                    word = null;
                    wordIndent = -1;
                } else if (line != null) {
                    if (wordIndent < 0) {
                        wordIndent = indent;
                    }
                    word = new WordBuilder();
                    line.words.add(word);
                }
            }
            if (line == null) {
                continue;
            }

            int colon = content.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String key = content.substring(0, colon).strip();
            String value = content.substring(colon + 1).strip();
            boolean forWord = word != null && wordIndent >= 0 && indent >= wordIndent;
            if (key.equals("words")) {
                word = null;
                continue;
            }
            switch (key) {
                case "text" -> {
                    if (forWord) {
                        word.text = unquote(value);
                    } else {
                        line.text = unquote(value);
                    }
                }
                case "start_ms" -> {
                    if (forWord) {
                        word.start = Long.parseLong(value);
                    } else {
                        line.start = Long.parseLong(value);
                    }
                }
                case "end_ms" -> {
                    if (forWord) {
                        word.end = Long.parseLong(value);
                    } else {
                        line.end = Long.parseLong(value);
                    }
                }
                default -> {
                }
            }
        }
        return lines;
    }

    private static List<LyricLine> build(List<LineBuilder> builders) {
        List<LyricLine> lines = new ArrayList<>();
        for (int i = 0; i < builders.size(); i++) {
            LineBuilder builder = builders.get(i);
            if (builder.start < 0 || builder.text.isBlank()) {
                continue;
            }
            long end = builder.end;
            if (end < builder.start) {
                end = i + 1 < builders.size() && builders.get(i + 1).start > builder.start
                        ? builders.get(i + 1).start
                        : builder.start + 6000;
            }

            List<LyricWord> words = new ArrayList<>();
            for (WordBuilder word : builder.words) {
                String text = word.text.strip();
                if (!text.isEmpty() && word.start >= 0) {
                    words.add(new LyricWord(text, word.start, Math.max(word.start, word.end)));
                }
            }
            if (words.isEmpty()) {
                words = WordTiming.estimate(builder.text, builder.start, end);
            }
            lines.add(new LyricLine(builder.start, end, words));
        }
        return lines;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1).replace("''", "'");
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        return value;
    }
}
