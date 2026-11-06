package dev.numbfede.lyricsmod;

import dev.numbfede.lyricsmod.core.BattleLayout;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.LyricLine;
import dev.numbfede.lyricsmod.core.LyricLine.LyricWord;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import dev.numbfede.lyricsmod.core.ScatterLayout;
import dev.numbfede.lyricsmod.core.WordGroups;
import dev.numbfede.lyricsmod.core.WordAnimator;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Impagina le parole e ne calcola l'animazione. Mondo e HUD disegnano lo stesso risultato. */
final class LyricsPainter {
    static final int ROW_HEIGHT = 12;
    private static final int COLOR_PREVIOUS = 0xB8B8B8;
    private static final float PREVIOUS_ALPHA = 0.5f;
    private static final float PREVIOUS_SCALE = 0.75f;

    /** Coordinate relative al centro del blocco di testo, in pixel del font. */
    /** {@code wordIndex} è la posizione nella riga corrente; le parole della riga precedente sono negative. */
    record PlacedWord(FormattedCharSequence text, float centerX, float centerY, int width, float textY, float scale, float rotationDeg,
                      int argb, int wordIndex) {
    }

    /** {@code width} è in unità del font, {@code x} e {@code layoutWidth} in pixel finali. */
    private record Slot(FormattedCharSequence text, float x, int width, float layoutWidth, int row, int wordIndex) {
    }

    /** I font bitmap inclusi sono disegnati in unità doppie (vedi tools/generate_bitmap_fonts.py). */
    private static final float BUNDLED_FONT_SCALE = 0.5f;
    private static final float BUNDLED_TEXT_Y = -1f;
    private static final float DEFAULT_TEXT_Y = -4.5f;

    private LyricsPainter() {
    }

    static List<PlacedWord> paint(Font font, LyricsConfig config, LyricsTimeline.Frame frame, int maxRowWidth,
                                  boolean withPrevious, long timeMs) {
        Style style = textStyle(config);
        boolean bundled = isBundled(config);
        float fontScale = bundled ? BUNDLED_FONT_SCALE : 1f;
        float textY = bundled ? BUNDLED_TEXT_Y : DEFAULT_TEXT_Y;
        List<Slot> slots = layout(font, frame.line(), style, maxRowWidth, fontScale);
        int rows = slots.isEmpty() ? 1 : slots.get(slots.size() - 1).row() + 1;
        float top = -rows * ROW_HEIGHT / 2f;

        List<PlacedWord> placed = new ArrayList<>();
        List<LyricWord> words = frame.line().words();
        float exit = 1f + (1f - frame.opacity()) * 0.12f;

        for (Slot slot : slots) {
            if (slot.wordIndex() >= frame.revealedWords()) {
                break;
            }
            LyricWord word = words.get(slot.wordIndex());
            boolean active = slot.wordIndex() == frame.revealedWords() - 1;
            WordAnimator.Look look = WordAnimator.look(config.style, config.palette, slot.wordIndex(),
                    frame.line().startMs(), frame.positionMs() - word.startMs(), active, timeMs);
            float y = top + slot.row() * ROW_HEIGHT + ROW_HEIGHT / 2f + look.yOffset();
            placed.add(new PlacedWord(slot.text(), slot.x() + slot.layoutWidth() / 2f, y, slot.width(), textY,
                    look.scale() * exit * fontScale, look.rotationDeg(), argb(look.rgb(), look.alpha() * frame.opacity()), slot.wordIndex()));
        }

        if (withPrevious && frame.previous() != null) {
            List<Slot> previous = layout(font, frame.previous(), style, maxRowWidth, fontScale);
            if (!previous.isEmpty()) {
                int lastRow = previous.get(previous.size() - 1).row();
                float y = top - ROW_HEIGHT * 0.8f;
                int color = argb(COLOR_PREVIOUS, PREVIOUS_ALPHA * frame.opacity());
                for (Slot slot : previous) {
                    if (slot.row() == lastRow) {
                        placed.add(new PlacedWord(slot.text(), (slot.x() + slot.layoutWidth() / 2f) * PREVIOUS_SCALE, y,
                                slot.width(), textY, PREVIOUS_SCALE * fontScale, 0f, color, -1 - slot.wordIndex()));
                    }
                }
            }
        }
        return placed;
    }

    /** Disposizione sparsa: a schermo c'è solo il gruppo corrente, ogni parola in un suo punto dell'area. */
    static List<PlacedWord> paintScattered(Font font, LyricsConfig config, LyricsTimeline.Frame frame, float areaWidth,
                                           float areaHeight, float crosshairX, float crosshairY, long timeMs) {
        Style style = textStyle(config);
        boolean bundled = isBundled(config);
        float fontScale = bundled ? BUNDLED_FONT_SCALE : 1f;
        float textY = bundled ? BUNDLED_TEXT_Y : DEFAULT_TEXT_Y;

        List<LyricWord> words = frame.line().words();
        WordGroups.Group group = WordGroups.current(words.size(), frame.revealedWords(), config.maxWords);
        int count = group.to() - group.from();
        List<FormattedCharSequence> texts = new ArrayList<>(count);
        int[] rawWidths = new int[count];
        float[] widths = new float[count];
        for (int i = 0; i < count; i++) {
            FormattedCharSequence text = sequence(words.get(group.from() + i).text(), style);
            texts.add(text);
            rawWidths[i] = font.width(text);
            widths[i] = rawWidths[i] * fontScale;
        }

        long seed = frame.line().startMs() + group.from() * 7919L;
        List<ScatterLayout.Placement> placements = ScatterLayout.place(widths, areaWidth, areaHeight, ROW_HEIGHT, seed, crosshairX, crosshairY);
        float exit = 1f + (1f - frame.opacity()) * 0.12f;
        boolean tilted = config.style == DisplayOptions.Style.PUNCHY;
        int visible = Math.min(count, frame.revealedWords() - group.from());
        List<PlacedWord> placed = new ArrayList<>(Math.max(0, visible));
        for (int i = 0; i < visible; i++) {
            int wordIndex = group.from() + i;
            ScatterLayout.Placement placement = placements.get(i);
            boolean active = wordIndex == frame.revealedWords() - 1;
            WordAnimator.Look look = WordAnimator.look(config.style, config.palette, wordIndex, frame.line().startMs(),
                    frame.positionMs() - words.get(wordIndex).startMs(), active, timeMs);
            placed.add(new PlacedWord(texts.get(i), placement.centerX(), placement.centerY() + look.yOffset(), rawWidths[i], textY,
                    look.scale() * exit * fontScale * placement.size(),
                    look.rotationDeg() + (tilted ? placement.rotationDeg() : 0f),
                    argb(look.rgb(), look.alpha() * frame.opacity()), wordIndex));
        }
        return placed;
    }

    /**
     * Parole da battaglia: un arco sopra l'avversario. Centro in unità dell'arco (x da -1 a 1,
     * y da 0 ai fianchi a 1 sopra la testa); il renderer le porta nel mondo.
     */
    static List<PlacedWord> paintBattle(Font font, LyricsConfig config, LyricsTimeline.Frame frame, int maxWords, long timeMs) {
        Style style = textStyle(config);
        boolean bundled = isBundled(config);
        float fontScale = bundled ? BUNDLED_FONT_SCALE : 1f;
        float textY = bundled ? BUNDLED_TEXT_Y : DEFAULT_TEXT_Y;

        List<LyricWord> words = frame.line().words();
        WordGroups.Group group = WordGroups.current(words.size(), frame.revealedWords(), maxWords);
        int count = group.to() - group.from();
        long seed = frame.line().startMs() * 31 + group.from();
        List<BattleLayout.Placement> placements = BattleLayout.place(count, seed);
        float exit = 1f + (1f - frame.opacity()) * 0.12f;
        int visible = Math.min(count, frame.revealedWords() - group.from());
        List<PlacedWord> placed = new ArrayList<>(Math.max(0, visible));
        for (int i = 0; i < visible; i++) {
            int wordIndex = group.from() + i;
            BattleLayout.Placement placement = placements.get(i);
            FormattedCharSequence text = sequence(words.get(wordIndex).text(), style);
            boolean active = wordIndex == frame.revealedWords() - 1;
            WordAnimator.Look look = WordAnimator.look(config.style, config.palette, wordIndex, frame.line().startMs(),
                    frame.positionMs() - words.get(wordIndex).startMs(), active, timeMs);
            placed.add(new PlacedWord(text, placement.x() * placement.radius(), placement.y() * placement.radius(), font.width(text), textY,
                    look.scale() * exit * fontScale * placement.size(), look.rotationDeg() + placement.rotationDeg(),
                    argb(look.rgb(), look.alpha() * frame.opacity()), wordIndex));
        }
        return placed;
    }

    /** Gruppo di parole a schermo: serve a capire quando ne inizia uno nuovo. */
    static long groupKey(LyricsConfig config, LyricsTimeline.Frame frame) {
        if (config.layout == DisplayOptions.Layout.LINE) {
            return frame.line().startMs() * 64;
        }
        WordGroups.Group group = WordGroups.current(frame.line().words().size(), frame.revealedWords(), config.maxWords);
        return frame.line().startMs() * 64 + group.from();
    }

    private static boolean isBundled(LyricsConfig config) {
        return config.font != null && config.font.id != null && config.font.id.startsWith("numbfedelyrics:");
    }

    private static List<Slot> layout(Font font, LyricLine line, Style style, int maxRowWidth, float fontScale) {
        float space = font.width(sequence(" ", style)) * fontScale;
        List<Slot> slots = new ArrayList<>();
        List<Slot> row = new ArrayList<>();
        float rowWidth = 0;
        int rowIndex = 0;
        int index = 0;
        for (LyricWord word : line.words()) {
            FormattedCharSequence text = sequence(word.text(), style);
            int width = font.width(text);
            float layoutWidth = width * fontScale;
            if (!row.isEmpty() && rowWidth + space + layoutWidth > maxRowWidth) {
                center(row, rowWidth, slots);
                row = new ArrayList<>();
                rowWidth = 0;
                rowIndex++;
            }
            float x = row.isEmpty() ? 0 : rowWidth + space;
            row.add(new Slot(text, x, width, layoutWidth, rowIndex, index));
            rowWidth = row.size() == 1 ? layoutWidth : rowWidth + space + layoutWidth;
            index++;
        }
        if (!row.isEmpty()) {
            center(row, rowWidth, slots);
        }
        return slots;
    }

    private static void center(List<Slot> row, float rowWidth, List<Slot> into) {
        float shift = -rowWidth / 2f;
        for (Slot slot : row) {
            into.add(new Slot(slot.text(), slot.x() + shift, slot.width(), slot.layoutWidth(), slot.row(), slot.wordIndex()));
        }
    }

    private static FormattedCharSequence sequence(String text, Style style) {
        return Component.literal(text).withStyle(style).getVisualOrderText();
    }

    private static Style textStyle(LyricsConfig config) {
        Style style = Style.EMPTY.withBold(config.bold);
        DisplayOptions.FontChoice choice = config.font;
        if (choice != null && choice.id != null) {
            style = style.withFont(new FontDescription.Resource(Identifier.parse(choice.id)));
        }
        return style;
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.max(0x08, Math.min(0xFF, Math.round(alpha * 255)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
