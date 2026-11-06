package dev.numbfede.lyricsmod.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Stile "liquid glass" viola: vetro scuro traslucido, bordi chiari e riflessi in alto,
 * con lo smusso a gradino e il contorno bianco al passaggio del mouse tipici dei pulsanti di Minecraft.
 */
public final class Glass {
    public static final int ACCENT_FROM = 0xFFB388FF;
    public static final int ACCENT_TO = 0xFFFF71CE;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFFC9B8EA;
    public static final int TEXT_DISABLED = 0xFF8A7FA0;
    public static final int TEXT_ACCENT = 0xFFE2CCFF;

    private Glass() {
    }

    /** Pannello di vetro: {@code opacity} da 0 a 1 regola quanto si vede il mondo dietro. */
    public static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float opacity) {
        int x1 = x + width;
        int y1 = y + height;
        rounded(graphics, x, y, x1, y1, alpha(0x3A1E6E, opacity), alpha(0x170C33, opacity));
        // Riflesso morbido in alto, come la luce su una lastra curva.
        graphics.fillGradient(x + 2, y + 1, x1 - 2, y + Math.min(14, height / 2), 0x26FFFFFF, 0x00FFFFFF);
        ring(graphics, x, y, x1, y1, 0x80C9A7FF);
        graphics.fill(x + 2, y + 1, x1 - 2, y + 2, 0x40FFFFFF);
    }

    /**
     * Pulsante: vetro viola con lo smusso di Minecraft (luce sopra, ombra sotto) e il contorno
     * bianco quando ci passi sopra. Premuto, il contenuto scende di un pixel.
     */
    public static void button(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean hovered, boolean pressed,
                              boolean active) {
        int x1 = x + width;
        int y1 = y + height;
        int top;
        int bottom;
        if (!active) {
            top = 0x70342448;
            bottom = 0x70201530;
        } else if (hovered) {
            top = 0xD87C52DA;
            bottom = 0xD8432887;
        } else {
            top = 0xB8573696;
            bottom = 0xB82D1A56;
        }
        if (pressed) {
            int swap = top;
            top = bottom;
            bottom = swap;
        }
        rounded(graphics, x, y, x1, y1, top, bottom);
        if (active) {
            // Smusso a gradino, come i pulsanti di pietra del gioco.
            graphics.fill(x + 2, y + 1, x1 - 2, y + 2, pressed ? 0x40000000 : 0x60FFFFFF);
            graphics.fill(x + 2, y1 - 2, x1 - 2, y1 - 1, pressed ? 0x30FFFFFF : 0x60000000);
            // Riflesso di vetro sulla metà alta.
            graphics.fillGradient(x + 2, y + 2, x1 - 2, y + height / 2, 0x22FFFFFF, 0x00FFFFFF);
        }
        ring(graphics, x, y, x1, y1, !active ? 0x40FFFFFF : hovered ? 0xFFFFFFFF : 0x99A98BFF);
    }

    /** Interruttore a pillola, {@code progress} da 0 (spento) a 1 (acceso) per l'animazione. */
    public static void toggle(GuiGraphicsExtractor graphics, int x, int y, float progress, boolean active) {
        int width = 20;
        int height = 10;
        int x1 = x + width;
        int y1 = y + height;
        rounded(graphics, x, y, x1, y1, 0xA0000000, 0xA0201030);
        if (progress > 0.01f) {
            int on = x + 1 + Math.round((width - 2) * progress);
            horizontalGradient(graphics, x + 1, y + 1, on, y1 - 1, active ? ACCENT_FROM : 0xFF6E6680, active ? ACCENT_TO : 0xFF8E8698);
        }
        ring(graphics, x, y, x1, y1, active ? 0xB0FFFFFF : 0x50FFFFFF);
        int knob = x + 1 + Math.round((width - 10) * progress);
        rounded(graphics, knob, y + 1, knob + 8, y1 - 1, active ? 0xFFFFFFFF : 0xFFB0A8C0, active ? 0xFFE6DCFF : 0xFF9088A0);
    }

    /** Testo con una sfumatura da sinistra a destra, lettera per lettera. */
    public static void gradientText(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int from, int to) {
        int length = text.codePointCount(0, text.length());
        int cursor = x;
        int index = 0;
        for (int offset = 0; offset < text.length(); ) {
            int codePoint = text.codePointAt(offset);
            String letter = new String(Character.toChars(codePoint));
            float t = length <= 1 ? 0f : index / (float) (length - 1);
            graphics.text(font, letter, cursor, y, lerpColor(from, to, t), true);
            cursor += font.width(letter);
            offset += Character.charCount(codePoint);
            index++;
        }
    }

    /** Sfumatura orizzontale: colonne di un pixel, adatta a barre sottili. */
    public static void horizontalGradient(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int from, int to) {
        int width = x1 - x0;
        if (width <= 0) {
            return;
        }
        for (int i = 0; i < width; i++) {
            float t = width == 1 ? 0f : i / (float) (width - 1);
            graphics.fill(x0 + i, y0, x0 + i + 1, y1, lerpColor(from, to, t));
        }
    }

    /** Rettangolo con gli angoli smussati di due pixel, riempito con una sfumatura verticale. */
    public static void rounded(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int top, int bottom) {
        if (x1 - x0 < 4 || y1 - y0 < 4) {
            graphics.fillGradient(x0, y0, x1, y1, top, bottom);
            return;
        }
        graphics.fillGradient(x0 + 2, y0, x1 - 2, y1, top, bottom);
        graphics.fillGradient(x0 + 1, y0 + 1, x0 + 2, y1 - 1, top, bottom);
        graphics.fillGradient(x1 - 2, y0 + 1, x1 - 1, y1 - 1, top, bottom);
        graphics.fillGradient(x0, y0 + 2, x0 + 1, y1 - 2, top, bottom);
        graphics.fillGradient(x1 - 1, y0 + 2, x1, y1 - 2, top, bottom);
    }

    /** Bordo di un pixel che segue gli angoli smussati. */
    public static void ring(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color) {
        if (x1 - x0 < 4 || y1 - y0 < 4) {
            graphics.outline(x0, y0, x1 - x0, y1 - y0, color);
            return;
        }
        graphics.fill(x0 + 2, y0, x1 - 2, y0 + 1, color);
        graphics.fill(x0 + 2, y1 - 1, x1 - 2, y1, color);
        graphics.fill(x0, y0 + 2, x0 + 1, y1 - 2, color);
        graphics.fill(x1 - 1, y0 + 2, x1, y1 - 2, color);
        graphics.fill(x0 + 1, y0 + 1, x0 + 2, y0 + 2, color);
        graphics.fill(x1 - 2, y0 + 1, x1 - 1, y0 + 2, color);
        graphics.fill(x0 + 1, y1 - 2, x0 + 2, y1 - 1, color);
        graphics.fill(x1 - 2, y1 - 2, x1 - 1, y1 - 1, color);
    }

    /** Contorno tratteggiato, per gli elementi che si possono trascinare. */
    public static void dashed(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, int color) {
        for (int x = x0; x < x1; x += 4) {
            graphics.fill(x, y0, Math.min(x + 2, x1), y0 + 1, color);
            graphics.fill(x, y1 - 1, Math.min(x + 2, x1), y1, color);
        }
        for (int y = y0; y < y1; y += 4) {
            graphics.fill(x0, y, x0 + 1, Math.min(y + 2, y1), color);
            graphics.fill(x1 - 1, y, x1, Math.min(y + 2, y1), color);
        }
    }

    public static int lerpColor(int from, int to, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int a = Math.round(((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * clamped);
        int r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * clamped);
        int g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * clamped);
        int b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * clamped);
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static int alpha(int rgb, float opacity) {
        int a = Math.max(0, Math.min(255, Math.round(opacity * 255)));
        return a << 24 | (rgb & 0xFFFFFF);
    }
}
