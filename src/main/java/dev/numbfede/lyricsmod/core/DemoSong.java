package dev.numbfede.lyricsmod.core;

import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;

import java.util.ArrayList;
import java.util.List;

/** Brano dimostrativo con testo originale, per provare stili ed effetti senza un player. */
public final class DemoSong {
    public static final String TITLE = "Bouncy Demo";
    public static final String ARTIST = "Numbfede's Lyrics";

    private static final String[] LINES = {
            "Turn the music up and let the world move",
            "Every single word lands right on the beat",
            "Bouncing through the blocks under purple skies",
            "Sing it in the caves, sing it on the hills",
            "Numbfede's Lyrics playing in your world",
    };
    private static final long START_MS = 600;
    private static final long WORD_MS = 420;
    private static final long LINE_GAP_MS = 1300;

    private static final List<LyricLine> TIMELINE = build();
    public static final long DURATION_MS = TIMELINE.get(TIMELINE.size() - 1).endMs() + 1500;

    private DemoSong() {
    }

    public static List<LyricLine> lines() {
        return TIMELINE;
    }

    private static List<LyricLine> build() {
        List<LyricLine> lines = new ArrayList<>();
        long time = START_MS;
        for (String text : LINES) {
            long lineStart = time;
            List<LyricWord> words = new ArrayList<>();
            for (String word : text.split(" ")) {
                // Le parole lunghe durano un po' di più, come quando si canta.
                long duration = WORD_MS + word.length() * 25L;
                words.add(new LyricWord(word, time, time + duration));
                time += duration;
            }
            lines.add(new LyricLine(lineStart, time, words));
            time += LINE_GAP_MS;
        }
        return List.copyOf(lines);
    }
}
