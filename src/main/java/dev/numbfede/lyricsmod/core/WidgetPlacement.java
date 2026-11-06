package dev.numbfede.lyricsmod.core;

/**
 * Posizione del riquadro "in riproduzione". Le frazioni vanno da 0 (bordo sinistro o alto)
 * a 1 (bordo destro o basso) dello spazio libero, così il riquadro non esce mai dallo schermo
 * anche quando il titolo cambia lunghezza o la finestra viene ridimensionata.
 */
public final class WidgetPlacement {
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 3f;

    private WidgetPlacement() {
    }

    /** Coordinata del bordo sinistro o superiore. {@code size} è già moltiplicata per la scala. */
    public static float position(float fraction, float screen, float size) {
        float free = Math.max(0f, screen - size);
        return clamp01(fraction) * free;
    }

    /** Inverso di {@link #position}: dalla posizione trascinata alla frazione da salvare. */
    public static float fraction(float position, float screen, float size) {
        float free = screen - size;
        if (free <= 0f) {
            return 0f;
        }
        return clamp01(position / free);
    }

    public static float clampScale(float scale) {
        if (!Float.isFinite(scale)) {
            return 1f;
        }
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    private static float clamp01(float value) {
        if (!Float.isFinite(value)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, value));
    }
}
