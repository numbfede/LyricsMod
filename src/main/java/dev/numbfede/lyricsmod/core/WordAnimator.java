package dev.numbfede.lyricsmod.core;

/** Calcola l'aspetto di una parola in base a quanto tempo è passato da quando è stata cantata. */
public final class WordAnimator {
    public record Look(float scale, float yOffset, float alpha, float rotationDeg, int rgb) {
    }

    private WordAnimator() {
    }

    public static Look look(DisplayOptions.Style style, DisplayOptions.Palette palette, int wordIndex, long lineStartMs,
                            long ageMs, boolean active, long timeMs) {
        float seconds = Math.max(0, ageMs) / 1000f;
        if (style == DisplayOptions.Style.CLEAN) {
            float fade = Math.min(1f, seconds / 0.14f);
            float rise = 2.5f * (1f - fade) * (1f - fade);
            return new Look(1f, rise, fade, 0f, 0xFFFFFF);
        }

        // Molla smorzata: entra grande, rimbalza sotto la dimensione finale e si assesta.
        float scale = 1f + 1.2f * (float) (Math.exp(-12 * seconds) * Math.cos(15 * seconds));
        if (active) {
            scale += 0.06f;
        }
        float drop = -5f * (float) Math.exp(-14 * seconds);
        float alpha = Math.min(1f, seconds / 0.05f);

        // Inclinazione diversa per ogni parola, ma stabile finché resta a schermo.
        int hash = Long.hashCode(lineStartMs * 31 + wordIndex) * 0x9E3779B1;
        float side = (hash >>> 16 & 0xFF) / 127.5f - 1f;
        float rotation = side * (1.5f + 8f * (float) Math.exp(-9 * seconds));

        int colorIndex = wordIndex + (int) (lineStartMs / 1000);
        return new Look(scale, drop, alpha, rotation, palette.color(colorIndex, timeMs));
    }
}
