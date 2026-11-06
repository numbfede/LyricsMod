package dev.numbfede.lyricsmod.core;

/** Ritaglia al centro e rimpicciolisce le copertine con una media per area, senza scalettature. */
public final class ImageScaler {
    private ImageScaler() {
    }

    /** {@code argb} riga per riga; restituisce un quadrato {@code size} x {@code size}. */
    public static int[] squareThumbnail(int[] argb, int width, int height, int size) {
        if (argb == null || width <= 0 || height <= 0 || size <= 0 || argb.length < width * height) {
            throw new IllegalArgumentException("Invalid image");
        }
        int side = Math.min(width, height);
        int offsetX = (width - side) / 2;
        int offsetY = (height - side) / 2;
        int[] out = new int[size * size];
        double step = side / (double) size;
        for (int y = 0; y < size; y++) {
            int y0 = offsetY + (int) Math.floor(y * step);
            int y1 = Math.max(y0 + 1, offsetY + (int) Math.floor((y + 1) * step));
            for (int x = 0; x < size; x++) {
                int x0 = offsetX + (int) Math.floor(x * step);
                int x1 = Math.max(x0 + 1, offsetX + (int) Math.floor((x + 1) * step));
                long a = 0;
                long r = 0;
                long g = 0;
                long b = 0;
                int count = 0;
                for (int sy = y0; sy < Math.min(y1, height); sy++) {
                    for (int sx = x0; sx < Math.min(x1, width); sx++) {
                        int pixel = argb[sy * width + sx];
                        a += pixel >>> 24;
                        r += (pixel >> 16) & 0xFF;
                        g += (pixel >> 8) & 0xFF;
                        b += pixel & 0xFF;
                        count++;
                    }
                }
                if (count == 0) {
                    continue;
                }
                out[y * size + x] = (int) (a / count) << 24 | (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
            }
        }
        return out;
    }

    /** Copertina del brano dimostrativo: un gradiente viola con una nota stilizzata. */
    public static int[] demoCover(int size) {
        int[] out = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float t = (x + y) / (float) (2 * size - 2);
                int r = Math.round(0x6A + (0xFF - 0x6A) * t);
                int g = Math.round(0x2C + (0x71 - 0x2C) * t);
                int b = Math.round(0xF0 + (0xCE - 0xF0) * t);
                out[y * size + x] = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }
        // Nota: gambo e testa, in bianco.
        int stemX = size * 58 / 100;
        int stemWidth = Math.max(1, size / 16);
        for (int y = size * 22 / 100; y < size * 70 / 100; y++) {
            for (int x = stemX; x < stemX + stemWidth; x++) {
                out[y * size + x] = 0xFFFFFFFF;
            }
        }
        for (int y = size * 22 / 100; y < size * 22 / 100 + stemWidth * 2; y++) {
            for (int x = stemX; x < Math.min(size, stemX + size * 18 / 100); x++) {
                out[y * size + x] = 0xFFFFFFFF;
            }
        }
        float headX = stemX - size * 0.08f;
        float headY = size * 0.72f;
        float radius = size * 0.12f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x - headX) / 1.25f;
                float dy = y - headY;
                if (dx * dx + dy * dy <= radius * radius) {
                    out[y * size + x] = 0xFFFFFFFF;
                }
            }
        }
        return out;
    }
}
