package dev.numbfede.lyricsmod.core;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Parole da battaglia: un arco sopra il bersaglio, da sinistra a destra, così si leggono in ordine
 * e il corpo dell'avversario resta libero.
 */
public final class BattleLayout {
    private static final double START_DEG = 168;
    private static final double END_DEG = 12;
    private static final double JITTER_DEG = 6;
    private static final float MAX_ROTATION_DEG = 10f;

    /** {@code x} e {@code y} in unità dell'ellisse: x da -1 a 1, y da 0 (fianchi) a 1 (sopra la testa). */
    public record Placement(float x, float y, float radius, float size, float rotationDeg) {
    }

    private BattleLayout() {
    }

    public static List<Placement> place(int count, long seed) {
        List<Placement> placements = new ArrayList<>(Math.max(0, count));
        if (count <= 0) {
            return placements;
        }
        SplittableRandom random = new SplittableRandom(seed);
        double step = count == 1 ? 0 : (START_DEG - END_DEG) / (count - 1);
        double maxJitter = Math.min(JITTER_DEG, step * 0.35);
        for (int i = 0; i < count; i++) {
            double base = count == 1 ? 90 : START_DEG - step * i;
            double angle = Math.toRadians(base + (random.nextDouble() * 2 - 1) * maxJitter);
            float radius = 1f + (float) (random.nextDouble() * 0.25);
            float size = 0.9f + (float) (random.nextDouble() * 0.45);
            float rotation = (float) (random.nextDouble() * 2 - 1) * MAX_ROTATION_DEG;
            placements.add(new Placement((float) Math.cos(angle), (float) Math.sin(angle), radius, size, rotation));
        }
        return placements;
    }
}
