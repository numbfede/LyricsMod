package dev.numbfede.lyricsmod;

import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

import java.util.List;

/** Modalità "sopra la hotbar": non copre il centro dello schermo e non è visibile nel mondo. */
public final class LyricsHud implements HudElement {
    private static final int BOTTOM_MARGIN = 58;

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final CinematicDetector cinematic;

    public LyricsHud(LyricsEngine engine, LyricsConfig config, CinematicDetector cinematic) {
        this.engine = engine;
        this.config = config;
        this.cinematic = cinematic;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        // In cinematica i testi stanno nel mondo, per avere profondità e riflessi.
        if (!config.enabled || config.mode != DisplayOptions.Mode.HUD || cinematic.isActive()) {
            return;
        }
        LyricsTimeline.Frame frame = engine.frame();
        if (frame == null || frame.revealedWords() == 0) {
            return;
        }

        Font font = Minecraft.getInstance().font;
        float scale = config.scale;
        int maxWidth = Math.max(80, (int) ((graphics.guiWidth() - 40) / scale));
        List<LyricsPainter.PlacedWord> words = LyricsPainter.paint(font, config, frame, maxWidth, false, System.currentTimeMillis());

        float blockBottom = 0;
        for (LyricsPainter.PlacedWord word : words) {
            blockBottom = Math.max(blockBottom, word.centerY() + LyricsPainter.ROW_HEIGHT / 2f);
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(graphics.guiWidth() / 2f, graphics.guiHeight() - BOTTOM_MARGIN - blockBottom * scale);
        pose.rotate((float) Math.toRadians(config.tiltZ));
        pose.scale(scale, scale);
        drawWords(graphics, font, words);
        pose.popMatrix();
    }

    private void drawWords(GuiGraphicsExtractor graphics, Font font, List<LyricsPainter.PlacedWord> words) {
        Matrix3x2fStack pose = graphics.pose();
        for (LyricsPainter.PlacedWord word : words) {
            pose.pushMatrix();
            pose.translate(word.centerX(), word.centerY());
            pose.rotate((float) Math.toRadians(word.rotationDeg()));
            pose.scale(word.scale(), word.scale());
            int x = Math.round(-word.width() / 2f);
            int y = (int) Math.floor(word.textY() + 0.5f);
            if (config.outline) {
                int shadow = word.argb() & 0xFF000000;
                graphics.text(font, word.text(), x - 1, y, shadow, false);
                graphics.text(font, word.text(), x + 1, y, shadow, false);
                graphics.text(font, word.text(), x, y - 1, shadow, false);
                graphics.text(font, word.text(), x, y + 1, shadow, false);
            }
            graphics.text(font, word.text(), x, y, word.argb(), !config.outline);
            pose.popMatrix();
        }
    }
}
