package dev.numbfede.lyricsmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LyricsConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("lyricsmod");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean enabled = true;
    public DisplayOptions.Mode mode = DisplayOptions.Mode.WORLD;
    public DisplayOptions.Style style = DisplayOptions.Style.PUNCHY;
    public DisplayOptions.Layout layout = DisplayOptions.Layout.SCATTER;
    public DisplayOptions.Palette palette = DisplayOptions.Palette.NEON;
    public DisplayOptions.FontChoice font = DisplayOptions.FontChoice.ANTON;
    public boolean bold = false;
    public boolean outline = true;
    public boolean showPrevious = true;
    public boolean followVertical = true;
    public boolean seeThrough = true;
    public boolean showInCinematics = true;
    public int offsetMs = 0;
    public float scale = 1.0f;
    public float distance = 6.0f;
    public float height = 0.6f;
    public float tiltX = 0f;
    public float tiltY = 0f;
    public float tiltZ = 0f;
    public int maxWords = 7;
    public float spreadWidth = 0.7f;
    public float spreadHeight = 0.55f;
    public float spreadX = 0f;
    public float spreadY = 0f;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("lyricsmod.json");
    }

    public static LyricsConfig load() {
        Path path = path();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                LyricsConfig config = GSON.fromJson(reader, LyricsConfig.class);
                if (config != null) {
                    config.fillMissing();
                    return config;
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Invalid configuration, using defaults: {}", e.toString());
            }
        }
        return new LyricsConfig();
    }

    /** Un valore sconosciuto nel file diventa null: si torna al predefinito invece di andare in crash. */
    private void fillMissing() {
        LyricsConfig defaults = new LyricsConfig();
        mode = mode == null ? defaults.mode : mode;
        style = style == null ? defaults.style : style;
        layout = layout == null ? defaults.layout : layout;
        palette = palette == null ? defaults.palette : palette;
        font = font == null ? defaults.font : font;
    }

    public void save() {
        try (Writer writer = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
            GSON.toJson(this, writer);
        } catch (IOException e) {
            LOGGER.warn("Could not save configuration: {}", e.toString());
        }
    }
}
