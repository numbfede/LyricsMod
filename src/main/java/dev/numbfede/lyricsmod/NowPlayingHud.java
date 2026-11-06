package dev.numbfede.lyricsmod;

import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.core.WidgetPlacement;
import dev.numbfede.lyricsmod.ui.Glass;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/** Riquadro minimale "in riproduzione": copertina, titolo, artista e avanzamento, in vetro viola. */
public final class NowPlayingHud implements HudElement {
    static final int HEIGHT = 34;
    private static final int PADDING = 4;
    private static final int COVER = 26;
    private static final int TEXT_X = PADDING + COVER + 6;
    private static final int MIN_TEXT = 70;
    private static final int MAX_TEXT = 140;
    private static final int RIGHT_SPACE = 14;

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final CinematicDetector cinematic;
    private final CoverArt cover;

    /** Ultima posizione disegnata, in coordinate dell'interfaccia: serve al menu per trascinarlo. */
    private volatile float boundsX;
    private volatile float boundsY;
    private volatile float boundsWidth;
    private volatile float boundsHeight;
    private volatile boolean drawn;

    public NowPlayingHud(LyricsEngine engine, LyricsConfig config, CinematicDetector cinematic, CoverArt cover) {
        this.engine = engine;
        this.config = config;
        this.cinematic = cinematic;
        this.cover = cover;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        drawn = false;
        if (!config.widgetEnabled || cinematic.isActive()) {
            return;
        }
        LyricsEngine.NowPlaying playing = engine.nowPlaying();
        boolean placeholder = playing == null;
        if (placeholder && !engine.previewActive()) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        String title = placeholder ? Component.translatable("numbfedelyrics.widget.nothing").getString() : playing.title();
        String artist = placeholder ? Component.translatable("numbfedelyrics.widget.hint").getString() : playing.artist();
        int textWidth = Math.max(MIN_TEXT, Math.min(MAX_TEXT, Math.max(font.width(title) + RIGHT_SPACE, font.width(artist))));
        int width = TEXT_X + textWidth + PADDING + 2;

        float scale = WidgetPlacement.clampScale(config.widgetScale);
        float x = WidgetPlacement.position(config.widgetX, graphics.guiWidth(), width * scale);
        float y = WidgetPlacement.position(config.widgetY, graphics.guiHeight(), HEIGHT * scale);
        boundsX = x;
        boundsY = y;
        boundsWidth = width * scale;
        boundsHeight = HEIGHT * scale;
        drawn = true;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);

        Glass.panel(graphics, 0, 0, width, HEIGHT, 0.66f);
        drawCover(graphics, font, placeholder || playing.demo(), placeholder);

        int textRight = width - PADDING - 2;
        graphics.text(font, fit(font, title, textRight - RIGHT_SPACE - TEXT_X), TEXT_X, 7, 0xFFFFFFFF, true);
        graphics.text(font, fit(font, artist, textRight - TEXT_X), TEXT_X, 17, 0xFFCDB8FF, false);
        if (!placeholder) {
            if (playing.playing()) {
                drawEqualizer(graphics, width - PADDING - 9, 14);
            }
            if (config.widgetProgress && playing.durationMs() > 0) {
                float progress = Math.max(0f, Math.min(1f, playing.positionMs() / (float) playing.durationMs()));
                graphics.fill(TEXT_X, 28, textRight, 29, 0x40FFFFFF);
                int filled = TEXT_X + Math.round((textRight - TEXT_X) * progress);
                if (filled > TEXT_X) {
                    Glass.horizontalGradient(graphics, TEXT_X, 28, filled, 29, 0xFFB388FF, 0xFFFF71CE);
                }
            }
        }
        pose.popMatrix();
    }

    private void drawCover(GuiGraphicsExtractor graphics, Font font, boolean demo, boolean placeholder) {
        Identifier texture = config.widgetCover && !placeholder ? cover.texture(demo) : null;
        int x = PADDING;
        int y = PADDING;
        if (texture != null) {
            int size = CoverArt.size();
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0f, 0f, COVER, COVER, size, size, size, size);
        } else {
            graphics.fillGradient(x, y, x + COVER, y + COVER, 0xFF6A2CF0, 0xFFFF71CE);
            graphics.centeredText(font, "♪", x + COVER / 2, y + COVER / 2 - 4, 0xFFFFFFFF);
        }
        // Bordo sottile di vetro sopra la copertina.
        graphics.outline(x, y, COVER, COVER, 0x55FFFFFF);
    }

    /** Tre barrette che ballano mentre il brano suona. */
    private static void drawEqualizer(GuiGraphicsExtractor graphics, int x, int bottom) {
        long time = System.currentTimeMillis();
        for (int i = 0; i < 3; i++) {
            double phase = time / 140.0 + i * 1.9;
            int height = 2 + (int) Math.round((Math.sin(phase) * 0.5 + 0.5) * 6);
            graphics.fill(x + i * 3, bottom - height, x + i * 3 + 2, bottom, 0xFFE2CCFF);
        }
    }

    private static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        String ellipsis = "…";
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(ellipsis))) + ellipsis;
    }

    /** Il riquadro è stato disegnato in questo frame e il punto è al suo interno. */
    public boolean contains(double mouseX, double mouseY) {
        return drawn && mouseX >= boundsX && mouseX < boundsX + boundsWidth && mouseY >= boundsY && mouseY < boundsY + boundsHeight;
    }

    public boolean visible() {
        return drawn;
    }

    public float boundsX() {
        return boundsX;
    }

    public float boundsY() {
        return boundsY;
    }

    public float boundsWidth() {
        return boundsWidth;
    }

    public float boundsHeight() {
        return boundsHeight;
    }
}
