package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lettore del TTML di AMLL TTML DB: ogni span del corpo è una parola o una sillaba.
 * Parser minimo senza dipendenze, perché non tutti i launcher includono il modulo XML di Java.
 * Salta traduzioni, romanizzazioni e seconde voci, che si sovrapporrebbero alla riga principale.
 */
public final class TtmlParser {
    private static final Pattern TAG = Pattern.compile("<(/?)([\\w:.-]+)((?:\\s+[\\w:.-]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'))*)\\s*(/?)>");
    private static final Pattern ATTRIBUTE = Pattern.compile("([\\w:.-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private static final Pattern ENTITY = Pattern.compile("&(?:#(\\d+)|#x([0-9a-fA-F]+)|(amp|lt|gt|quot|apos));");

    public record Parsed(List<LyricLine> lines, long durationMs) {
        public static final Parsed EMPTY = new Parsed(List.of(), 0);
    }

    private static final class WordBuilder {
        final StringBuilder text = new StringBuilder();
        long start;
        long end;
        boolean open;
    }

    private TtmlParser() {
    }

    public static Parsed parse(String ttml) {
        if (ttml == null || ttml.isBlank()) {
            return Parsed.EMPTY;
        }
        try {
            return read(ttml);
        } catch (RuntimeException e) {
            return Parsed.EMPTY;
        }
    }

    private static Parsed read(String ttml) {
        int bodyIndex = ttml.indexOf("<body");
        if (bodyIndex < 0) {
            return Parsed.EMPTY;
        }

        List<LyricLine> lines = new ArrayList<>();
        long duration = 0;
        Matcher tag = TAG.matcher(ttml);
        int position = bodyIndex;

        long lineStart = -1;
        long lineEnd = -1;
        List<LyricWord> words = null;
        WordBuilder word = null;
        Deque<String> spans = new ArrayDeque<>();
        int ignoredDepth = 0;

        while (tag.find(position)) {
            String between = ttml.substring(position, tag.start());
            position = tag.end();

            if (words != null && ignoredDepth == 0 && !between.isEmpty()) {
                String text = decode(between);
                if (spans.isEmpty()) {
                    // Spazio tra due span: la parola è finita.
                    if (text.isBlank() && word != null) {
                        word = flush(word, words);
                    }
                } else if (word != null) {
                    word.text.append(text);
                }
            }

            String name = tag.group(2);
            boolean closing = !tag.group(1).isEmpty();
            boolean selfClosing = !tag.group(4).isEmpty();
            String attributes = tag.group(3);

            if (name.equals("body") && !closing) {
                String value = attribute(attributes, "dur");
                duration = value == null ? 0 : parseTime(value);
            } else if (name.equals("p")) {
                if (!closing) {
                    lineStart = parseTime(attribute(attributes, "begin"));
                    lineEnd = parseTime(attribute(attributes, "end"));
                    words = new ArrayList<>();
                    word = null;
                    spans.clear();
                    ignoredDepth = 0;
                } else if (words != null) {
                    if (word != null) {
                        flush(word, words);
                        word = null;
                    }
                    if (!words.isEmpty() && lineStart >= 0) {
                        lines.add(new LyricLine(lineStart, Math.max(lineStart, lineEnd), words));
                    }
                    words = null;
                }
            } else if (name.equals("span") && words != null) {
                if (!closing) {
                    String role = attribute(attributes, "ttm:role");
                    boolean ignored = role != null;
                    if (!selfClosing) {
                        spans.push(ignored ? "ignored" : "word");
                    }
                    if (ignored) {
                        ignoredDepth += selfClosing ? 0 : 1;
                    } else if (ignoredDepth == 0 && !selfClosing) {
                        long start = parseTime(attribute(attributes, "begin"));
                        long end = parseTime(attribute(attributes, "end"));
                        if (word == null) {
                            word = new WordBuilder();
                            word.start = start;
                        } else if (isSeparateUnit(word)) {
                            // Le scritture senza spazi vanno mostrate carattere per carattere.
                            word = flush(word, words);
                            word = new WordBuilder();
                            word.start = start;
                        }
                        word.end = end;
                        word.open = true;
                    }
                } else if (!spans.isEmpty()) {
                    String kind = spans.pop();
                    if (kind.equals("ignored")) {
                        ignoredDepth--;
                    } else if (word != null && ignoredDepth == 0) {
                        word.open = false;
                        // Uno spazio dentro lo span chiude la parola.
                        int length = word.text.length();
                        if (length > 0 && Character.isWhitespace(word.text.charAt(length - 1))) {
                            word = flush(word, words);
                        }
                    }
                }
            }
        }
        return new Parsed(lines, duration);
    }

    private static boolean isSeparateUnit(WordBuilder word) {
        int length = word.text.length();
        return length > 0 && isCjk(word.text.codePointBefore(length));
    }

    private static boolean isCjk(int codePoint) {
        Character.UnicodeScript script = Character.UnicodeScript.of(codePoint);
        return script == Character.UnicodeScript.HAN
                || script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA;
    }

    private static WordBuilder flush(WordBuilder word, List<LyricWord> words) {
        String text = word.text.toString().strip();
        if (!text.isEmpty()) {
            words.add(new LyricWord(text, word.start, Math.max(word.start, word.end)));
        }
        return null;
    }

    private static String attribute(String attributes, String name) {
        Matcher matcher = ATTRIBUTE.matcher(attributes);
        while (matcher.find()) {
            if (matcher.group(1).equals(name)) {
                return matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
            }
        }
        return null;
    }

    /** Accetta "1:23:45.678", "12:34.567", "1:28.356", "12.5" e "45". */
    static long parseTime(String value) {
        if (value == null) {
            return 0;
        }
        String clean = value.strip();
        if (clean.endsWith("s")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        String[] parts = clean.split(":");
        double seconds = 0;
        for (String part : parts) {
            seconds = seconds * 60 + Double.parseDouble(part);
        }
        return Math.round(seconds * 1000);
    }

    private static String decode(String text) {
        if (text.indexOf('&') < 0) {
            return text;
        }
        Matcher matcher = ENTITY.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String replacement;
            if (matcher.group(1) != null) {
                replacement = new String(Character.toChars(Integer.parseInt(matcher.group(1))));
            } else if (matcher.group(2) != null) {
                replacement = new String(Character.toChars(Integer.parseInt(matcher.group(2), 16)));
            } else {
                replacement = switch (matcher.group(3)) {
                    case "amp" -> "&";
                    case "lt" -> "<";
                    case "gt" -> ">";
                    case "quot" -> "\"";
                    default -> "'";
                };
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
