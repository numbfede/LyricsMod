package dev.numbfede.lyricsmod.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Da 26.4 l'HUD riceve solo il GuiGraphicsExtractor. */
public abstract class CompatHud implements HudElement {
    protected abstract void draw(GuiGraphicsExtractor graphics);

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics) {
        draw(graphics);
    }
}
