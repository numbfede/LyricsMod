package dev.numbfede.lyricsmod.core;

import java.util.List;

public record LyricLine(long startMs, long endMs, List<LyricWord> words) {
    public record LyricWord(String text, long startMs, long endMs) {
    }
}
