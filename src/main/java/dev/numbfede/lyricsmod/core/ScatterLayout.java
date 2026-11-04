package dev.numbfede.lyricsmod.core;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Sparge le parole di una riga nell'area visibile mantenendo l'ordine di lettura.
 * Ogni passata va da sinistra a destra e le parole non si sovrappongono mai in orizzontale.
 * Le righe troppo lunghe usano più passate, una sotto l'altra. A parità di riga il risultato non cambia.
 */
public final class ScatterLayout {
    private static final float MIN_SIZE = 0.95f;
    private static final float MAX_SIZE = 1.5f;
    private static final float GAP = 6f;
    private static final float MAX_ROTATION_DEG = 7f;
    /** Seno dell'inclinazione massima: una parola storta occupa più spazio della sua altezza. */
    private static final float TILT_MARGIN = 0.15f;

    public record Placement(float centerX, float centerY, float size, float rotationDeg) {
    }

    private ScatterLayout() {
    }

    /** Coordinate relative al centro dell'area; {@code widths} a dimensione 1. */
    public static List<Placement> place(float[] widths, float areaWidth, float areaHeight, float rowHeight, long seed) {
        return place(widths, areaWidth, areaHeight, rowHeight, seed, 0f, 0f);
    }

    /** {@code crosshairX} e {@code crosshairY}: posizione del mirino rispetto al centro dell'area. */
    public static List<Placement> place(float[] widths, float areaWidth, float areaHeight, float rowHeight, long seed,
                                        float crosshairX, float crosshairY) {
        SplittableRandom random = new SplittableRandom(seed);
        int count = widths.length;
        // Margine ai lati per le estremità delle parole storte.
        float usableWidth = Math.max(1f, areaWidth - 2f * rowHeight * MAX_SIZE * TILT_MARGIN);
        float[] sizes = new float[count];
        for (int i = 0; i < count; i++) {
            float size = MIN_SIZE + (MAX_SIZE - MIN_SIZE) * (float) random.nextDouble();
            if (widths[i] > 0) {
                size = Math.min(size, usableWidth / widths[i]);
            }
            sizes[i] = size;
        }

        List<int[]> sweeps = new ArrayList<>();
        int start = 0;
        float used = 0;
        for (int i = 0; i < count; i++) {
            float needed = widths[i] * sizes[i] + (i > start ? GAP : 0);
            if (i > start && used + needed > usableWidth) {
                sweeps.add(new int[]{start, i});
                start = i;
                used = widths[i] * sizes[i];
            } else {
                used += needed;
            }
        }
        if (count > start) {
            sweeps.add(new int[]{start, count});
        }

        Placement[] placements = new Placement[count];
        float bandHeight = areaHeight / Math.max(1, sweeps.size());
        for (int s = 0; s < sweeps.size(); s++) {
            float bandCenter = -areaHeight / 2f + bandHeight * (s + 0.5f);
            placeSweep(widths, sizes, sweeps.get(s), usableWidth, areaHeight, bandCenter, bandHeight, rowHeight, crosshairX, crosshairY, random, placements);
        }
        return List.of(placements);
    }

    private static void placeSweep(float[] widths, float[] sizes, int[] range, float areaWidth, float areaHeight, float bandCenter,
                                   float bandHeight, float rowHeight, float crosshairX, float crosshairY,
                                   SplittableRandom random, Placement[] out) {
        int from = range[0];
        int to = range[1];
        float occupied = 0;
        for (int i = from; i < to; i++) {
            occupied += widths[i] * sizes[i];
        }
        occupied += GAP * (to - from - 1);

        // Lo spazio libero va distribuito a caso prima, tra e dopo le parole.
        float slack = Math.max(0, areaWidth - occupied);
        float[] shares = new float[to - from + 1];
        float totalShare = 0;
        for (int i = 0; i < shares.length; i++) {
            shares[i] = 0.2f + (float) random.nextDouble();
            totalShare += shares[i];
        }

        float cursor = -areaWidth / 2f;
        float previousY = Float.NaN;
        for (int i = from; i < to; i++) {
            cursor += slack * shares[i - from] / totalShare;
            float size = sizes[i];
            float width = widths[i] * size;
            float centerX = cursor + width / 2f;

            float halfRange = Math.max(0, (bandHeight - rowHeight * size - width * TILT_MARGIN) / 2f);
            float y = (float) (random.nextDouble() * 2 - 1) * halfRange;
            float minStep = Math.min(rowHeight * 1.2f, halfRange);
            if (!Float.isNaN(previousY) && Math.abs(y - previousY) < minStep) {
                float direction = previousY >= 0 ? -1f : 1f;
                y = Math.max(-halfRange, Math.min(halfRange, previousY + direction * minStep));
            }
            previousY = y;
            float centerY = bandCenter + y;

            // Il mirino resta libero.
            float crosshairClearance = rowHeight * size * 0.5f + 12f;
            if (Math.abs(centerX - crosshairX) < width / 2f + 12f && Math.abs(centerY - crosshairY) < crosshairClearance) {
                float direction = centerY >= crosshairY ? 1f : -1f;
                float halfWordHeight = rowHeight * size / 2f;
                if (Math.abs(crosshairY + direction * crosshairClearance) > areaHeight / 2f - halfWordHeight) {
                    direction = -direction; // Dall'altra parte c'è più spazio dentro l'area.
                }
                centerY = crosshairY + direction * crosshairClearance;
            }

            float rotation = (float) (random.nextDouble() * 2 - 1) * MAX_ROTATION_DEG;
            out[i] = new Placement(centerX, centerY, size, rotation);
            cursor += width + GAP;
        }
    }
}
