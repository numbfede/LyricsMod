package dev.numbfede.lyricsmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.WidgetPlacement;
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
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "numbfedelyrics.json";
    /** File della versione 1.6 e precedenti, quando la mod si chiamava ancora LyricsMod. */
    private static final String OLD_FILE = "lyricsmod.json";

    public boolean enabled = true;
    public DisplayOptions.Preset preset = DisplayOptions.Preset.BOUNCY;
    public DisplayOptions.Mode mode = DisplayOptions.Mode.WORLD;
    public DisplayOptions.Style style = DisplayOptions.Style.PUNCHY;
    public DisplayOptions.Layout layout = DisplayOptions.Layout.SCATTER;
    public DisplayOptions.Palette palette = DisplayOptions.Palette.NEON;
    public DisplayOptions.FontChoice font = DisplayOptions.FontChoice.ANTON;
    public DisplayOptions.Anchor anchor = DisplayOptions.Anchor.FOLLOW;
    public boolean bold = false;
    public boolean outline = true;
    public boolean showPrevious = true;
    public boolean followVertical = true;
    public boolean seeThrough = true;
    public boolean showInCinematics = true;
    /** La posizione segue subito la camera, solo la rotazione è ammorbidita: il testo non resta indietro correndo. */
    public boolean keepUp = true;
    /** Le parole non entrano in muri ed entità: vengono avvicinate restando uguali a schermo. */
    public boolean smartPlacement = true;
    /** Quando colpisci qualcuno le parole gli girano attorno alla testa. */
    public boolean battleWords = true;
    /** In modalità "fisse nel mondo" le parole si girano verso di te. */
    public boolean faceCamera = true;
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

    public boolean widgetEnabled = true;
    public boolean widgetCover = true;
    public boolean widgetProgress = true;
    /** Frazioni dello spazio libero: 0 bordo sinistro/alto, 1 bordo destro/basso. */
    public float widgetX = 0.01f;
    public float widgetY = 0.015f;
    public float widgetScale = 1.0f;

    /** Pannello del menu a destra invece che a sinistra. */
    public boolean menuRight = false;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE);
    }

    public static LyricsConfig load() {
        Path path = path();
        Path old = FabricLoader.getInstance().getConfigDir().resolve(OLD_FILE);
        boolean migrating = !Files.exists(path) && Files.exists(old);
        Path source = migrating ? old : path;
        if (Files.exists(source)) {
            try (Reader reader = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
                LyricsConfig config = GSON.fromJson(reader, LyricsConfig.class);
                if (config != null) {
                    config.fillMissing();
                    if (migrating) {
                        // Le impostazioni della versione precedente restano, ma senza preset: erano scelte a mano.
                        config.preset = DisplayOptions.Preset.CUSTOM;
                        config.save();
                        LOGGER.info("Settings imported from {}", OLD_FILE);
                    }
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
        preset = preset == null ? (mode == null ? defaults.preset : DisplayOptions.Preset.CUSTOM) : preset;
        mode = mode == null ? defaults.mode : mode;
        style = style == null ? defaults.style : style;
        layout = layout == null ? defaults.layout : layout;
        palette = palette == null ? defaults.palette : palette;
        font = font == null ? defaults.font : font;
        anchor = anchor == null ? defaults.anchor : anchor;
        widgetScale = WidgetPlacement.clampScale(widgetScale);
        if (!Float.isFinite(widgetX) || !Float.isFinite(widgetY)) {
            widgetX = defaults.widgetX;
            widgetY = defaults.widgetY;
        }
    }

    /** Applica un preset: cambia solo l'aspetto e la posizione, non sincronizzazione, widget o accensione. */
    public void apply(DisplayOptions.Preset target) {
        if (target == DisplayOptions.Preset.CUSTOM) {
            preset = target;
            return;
        }
        LyricsConfig base = new LyricsConfig();
        mode = base.mode;
        style = base.style;
        layout = base.layout;
        palette = base.palette;
        font = base.font;
        anchor = base.anchor;
        bold = base.bold;
        outline = base.outline;
        showPrevious = base.showPrevious;
        followVertical = base.followVertical;
        seeThrough = base.seeThrough;
        keepUp = base.keepUp;
        smartPlacement = base.smartPlacement;
        battleWords = base.battleWords;
        faceCamera = base.faceCamera;
        scale = base.scale;
        distance = base.distance;
        height = base.height;
        tiltX = base.tiltX;
        tiltY = base.tiltY;
        tiltZ = base.tiltZ;
        maxWords = base.maxWords;
        spreadWidth = base.spreadWidth;
        spreadHeight = base.spreadHeight;
        spreadX = base.spreadX;
        spreadY = base.spreadY;

        switch (target) {
            case BOUNCY -> {
                // I valori predefiniti sono già lo stile Bouncy.
            }
            case CINEMATIC -> {
                style = DisplayOptions.Style.CLEAN;
                layout = DisplayOptions.Layout.LINE;
                palette = DisplayOptions.Palette.WHITE;
                font = DisplayOptions.FontChoice.BEBAS;
                scale = 1.4f;
                distance = 7f;
                height = -0.4f;
                followVertical = false;
            }
            case MINIMAL -> {
                mode = DisplayOptions.Mode.HUD;
                style = DisplayOptions.Style.CLEAN;
                palette = DisplayOptions.Palette.WHITE;
                font = DisplayOptions.FontChoice.MINECRAFT;
                scale = 0.9f;
                outline = false;
            }
            case KARAOKE -> {
                layout = DisplayOptions.Layout.LINE;
                palette = DisplayOptions.Palette.CANDY;
                font = DisplayOptions.FontChoice.POPPINS;
                bold = true;
                scale = 1.15f;
                height = 0.2f;
            }
            case PVP -> {
                palette = DisplayOptions.Palette.FIRE;
                font = DisplayOptions.FontChoice.BANGERS;
                maxWords = 5;
                scale = 0.9f;
                spreadWidth = 0.8f;
                spreadHeight = 0.45f;
                spreadY = 0.18f;
            }
            case FLOOR -> {
                anchor = DisplayOptions.Anchor.FLOOR;
                palette = DisplayOptions.Palette.VAPORWAVE;
                maxWords = 5;
                scale = 1.6f;
                distance = 5f;
                battleWords = false;
            }
            default -> {
            }
        }
        preset = target;
    }

    public void save() {
        try (Writer writer = Files.newBufferedWriter(path(), StandardCharsets.UTF_8)) {
            GSON.toJson(this, writer);
        } catch (IOException e) {
            LOGGER.warn("Could not save configuration: {}", e.toString());
        }
    }
}
