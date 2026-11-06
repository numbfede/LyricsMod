package dev.numbfede.lyricsmod;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.numbfede.lyricsmod.core.ImageScaler;
import dev.numbfede.lyricsmod.media.MediaWatcher.MediaState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Copertina del brano in riproduzione. Le immagini si leggono e si rimpiccioliscono in un thread a parte;
 * il thread di rendering carica solo la texture finita.
 * Fonti: la miniatura di Windows, l'indirizzo che dà Spotify su macOS, altrimenti la ricerca di iTunes.
 */
public final class CoverArt {
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final int SIZE = 128;
    private static final int CACHE_SIZE = 24;
    private static final long FALLBACK_DELAY_MS = 2500;
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String USER_AGENT = "NumbfedesLyrics/1.7.0 (https://numbfede.com)";
    private static final String DEMO_KEY = "\u0000demo";

    private record Pixels(String key, int[] argb) {
    }

    private final Path coverFile;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "NumbfedesLyrics-Cover");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, int[]> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, int[]> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private volatile String trackKey = "";
    private volatile long trackSinceMs;
    private volatile long lastCoverId;
    private volatile String lastArtworkUrl = "";
    private volatile boolean haveCover;
    private volatile boolean fallbackTried;
    /** Ultima copertina pronta; il rendering la carica quando cambia. */
    private volatile Pixels latest;

    /** Solo sul thread di rendering. */
    private Identifier texture;
    private String textureKey = "";
    private int[] uploaded;
    private int textureCounter;

    public CoverArt(Path coverFile) {
        this.coverFile = coverFile;
    }

    /** Dal thread del lettore multimediale. */
    public void onMedia(MediaState state) {
        if (!state.active() || state.title().isBlank()) {
            trackKey = "";
            return;
        }
        String key = (state.title() + "\n" + state.artist()).toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (!key.equals(trackKey)) {
            trackKey = key;
            trackSinceMs = now;
            haveCover = false;
            fallbackTried = false;
            lastArtworkUrl = "";
            int[] cached;
            synchronized (cache) {
                cached = cache.get(key);
            }
            if (cached != null) {
                haveCover = true;
                latest = new Pixels(key, cached);
            }
        }

        if (state.coverId() != 0 && state.coverId() != lastCoverId) {
            lastCoverId = state.coverId();
            try {
                // Lo script può già sovrascrivere il file col brano seguente: si legge subito.
                byte[] bytes = Files.readAllBytes(coverFile);
                worker.execute(() -> decodeAndPublish(key, bytes));
            } catch (IOException e) {
                LOGGER.debug("Cover file not readable: {}", e.toString());
            }
        } else if (!state.artworkUrl().isBlank() && !state.artworkUrl().equals(lastArtworkUrl)) {
            lastArtworkUrl = state.artworkUrl();
            String url = state.artworkUrl();
            worker.execute(() -> download(key, url));
        }

        if (!haveCover && !fallbackTried && now - trackSinceMs > FALLBACK_DELAY_MS) {
            fallbackTried = true;
            String title = state.title();
            String artist = state.artist();
            worker.execute(() -> searchItunes(key, title, artist));
        }
    }

    private void download(String key, String url) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200 && response.body().length <= MAX_BYTES) {
                decodeAndPublish(key, response.body());
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("Cover download failed: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Ultima possibilità: la copertina dal catalogo di iTunes, che non chiede chiavi. */
    private void searchItunes(String key, String title, String artist) {
        if (!key.equals(trackKey) || haveCover) {
            return;
        }
        String term = (artist + " " + title).strip();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("https://itunes.apple.com/search?media=music&entity=song&limit=1&term="
                            + URLEncoder.encode(term, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return;
            }
            JsonArray results = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("results");
            if (results == null || results.isEmpty()) {
                return;
            }
            JsonObject first = results.get(0).getAsJsonObject();
            if (!first.has("artworkUrl100") || first.get("artworkUrl100").isJsonNull()) {
                return;
            }
            String url = first.get("artworkUrl100").getAsString().replace("100x100bb", "300x300bb");
            download(key, url);
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("Cover search failed: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void decodeAndPublish(String key, byte[] bytes) {
        int[] pixels = decode(bytes);
        if (pixels == null) {
            return;
        }
        synchronized (cache) {
            cache.put(key, pixels);
        }
        if (key.equals(trackKey)) {
            haveCover = true;
            latest = new Pixels(key, pixels);
        }
    }

    /** JPEG o PNG in un quadrato {@link #SIZE}x{@link #SIZE}. Null se l'immagine non si legge. */
    private static int[] decode(byte[] bytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                return null;
            }
            int width = image.getWidth();
            int height = image.getHeight();
            int[] argb = image.getRGB(0, 0, width, height, null, 0, width);
            return ImageScaler.squareThumbnail(argb, width, height, SIZE);
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("Cover not decodable: {}", e.toString());
            return null;
        } catch (LinkageError e) {
            // Un'installazione di Java senza il modulo delle immagini: niente copertina, ma niente crash.
            LOGGER.warn("Cover art unavailable: {}", e.toString());
            return null;
        }
    }

    /**
     * Texture della copertina del brano attuale, o null. Solo sul thread di rendering.
     * {@code demo} mostra la copertina del brano dimostrativo.
     */
    public Identifier texture(boolean demo) {
        if (demo) {
            if (!DEMO_KEY.equals(textureKey)) {
                upload(DEMO_KEY, ImageScaler.demoCover(SIZE));
            }
            return texture;
        }
        Pixels next = latest;
        String key = trackKey;
        if (next == null || key.isEmpty() || !next.key().equals(key)) {
            return null;
        }
        if (!key.equals(textureKey) || uploaded != next.argb()) {
            upload(key, next.argb());
        }
        return texture;
    }

    private void upload(String key, int[] argb) {
        Minecraft minecraft = Minecraft.getInstance();
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                image.setPixel(x, y, argb[y * SIZE + x] | 0xFF000000);
            }
        }
        Identifier previous = texture;
        Identifier next = Identifier.fromNamespaceAndPath("numbfedelyrics", "cover/" + (++textureCounter));
        minecraft.getTextureManager().register(next, new DynamicTexture(() -> "Numbfede's Lyrics cover", image));
        texture = next;
        textureKey = key;
        uploaded = argb;
        if (previous != null) {
            minecraft.getTextureManager().release(previous);
        }
    }

    /** Dimensione della texture, per disegnarla intera. */
    public static int size() {
        return SIZE;
    }
}
