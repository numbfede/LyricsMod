package dev.numbfede.lyricsmod.core;

/** Scelte di visualizzazione salvate nella configurazione. */
public final class DisplayOptions {
    private DisplayOptions() {
    }

    public enum Mode { WORLD, HUD }

    public enum Style { PUNCHY, CLEAN }

    public enum Layout { SCATTER, LINE }

    /** Dove vivono le parole: davanti agli occhi, ferme nel mondo o stese sul pavimento. */
    public enum Anchor { FOLLOW, WORLD, FLOOR }

    /** Combinazioni pronte. {@code CUSTOM} indica che il giocatore ha cambiato qualcosa a mano. */
    public enum Preset { BOUNCY, CINEMATIC, MINIMAL, KARAOKE, PVP, FLOOR, CUSTOM }

    public enum FontChoice {
        MINECRAFT(null),
        UNIFORM("minecraft:uniform"),
        ANTON("numbfedelyrics:anton"),
        BEBAS("numbfedelyrics:bebas"),
        BANGERS("numbfedelyrics:bangers"),
        POPPINS("numbfedelyrics:poppins"),
        MARKER("numbfedelyrics:marker");

        public final String id;

        FontChoice(String id) {
            this.id = id;
        }
    }

    public enum Palette {
        NEON(0xFF3CAC, 0x00E5FF, 0xFFE600, 0x7CFF4F),
        RAINBOW(0f, 1f),
        AURORA(0.33f, 0.8f),
        LAVA_FLOW(0.98f, 0.14f),
        OCEAN_FLOW(0.47f, 0.68f),
        SUNSET(0xFF5E62, 0xFF9966, 0xFFD86F, 0xFF4E8B),
        ICE(0x7FDBFF, 0xB8F1FF, 0xFFFFFF, 0x8EA7FF),
        FIRE(0xFF3B1D, 0xFF7A00, 0xFFC800, 0xFFFFFF),
        PASTEL(0xFFB3C6, 0xBDE0FE, 0xCDEAC0, 0xFFE5A0, 0xD7BCF5),
        CANDY(0xFF5DA2, 0xFFD166, 0x7BDFF2, 0xB388FF),
        VAPORWAVE(0xFF71CE, 0x01CDFE, 0x05FFA1, 0xB967FF, 0xFFFB96),
        CYBERPUNK(0xFCEE0A, 0x00F0FF, 0xFF003C),
        OCEAN(0x00B4D8, 0x48CAE4, 0x90E0EF, 0x0096FF),
        FOREST(0x7BE495, 0xB5E550, 0x3DDC97, 0xE9F5A1),
        GOLD(0xFFD700, 0xFFF1A8, 0xF5B301),
        ROYAL(0xA855F7, 0xD8B4FE, 0x7C8CFF, 0xF0ABFC),
        MATRIX(0x00FF41, 0x7CFFA0, 0x00C832),
        BLOOD(0xFF1A1A, 0xFF5C5C, 0xFFFFFF),
        WHITE(0xFFFFFF);

        private static final long FLOW_PERIOD_MS = 4000;

        private final int[] colors;
        private final boolean animated;
        private final float hueStart;
        private final float hueEnd;

        Palette(int... colors) {
            this.colors = colors;
            this.animated = false;
            this.hueStart = 0f;
            this.hueEnd = 0f;
        }

        /** Colori animati: la tinta scorre nel tempo tra {@code hueStart} e {@code hueEnd}. */
        Palette(float hueStart, float hueEnd) {
            this.colors = new int[0];
            this.animated = true;
            this.hueStart = hueStart;
            this.hueEnd = hueEnd;
        }

        public int color(int wordIndex, long timeMs) {
            if (!animated) {
                return colors[Math.floorMod(wordIndex, colors.length)];
            }
            // Il modulo va fatto sul long: un orario in millisecondi non entra in un float senza perdere i decimali.
            float time = Math.floorMod(timeMs, FLOW_PERIOD_MS) / (float) FLOW_PERIOD_MS;
            float phase = fraction(time + Math.floorMod(wordIndex, 100) * 0.13f);
            float span = hueEnd >= hueStart ? hueEnd - hueStart : hueEnd + 1f - hueStart;
            // Le gamme parziali vanno avanti e indietro, così non saltano da un estremo all'altro.
            float position = span >= 1f ? phase : 1f - Math.abs(phase * 2f - 1f);
            return hsv(fraction(hueStart + span * position));
        }

        private static float fraction(float value) {
            return value - (float) Math.floor(value);
        }

        private static int hsv(float hue) {
            float h = fraction(hue) * 6f;
            float x = 1f - Math.abs(h % 2f - 1f);
            float r;
            float g;
            float b;
            if (h < 1) { r = 1; g = x; b = 0; }
            else if (h < 2) { r = x; g = 1; b = 0; }
            else if (h < 3) { r = 0; g = 1; b = x; }
            else if (h < 4) { r = 0; g = x; b = 1; }
            else if (h < 5) { r = x; g = 0; b = 1; }
            else { r = 1; g = 0; b = x; }
            return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
        }
    }
}
