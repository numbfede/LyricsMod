package dev.numbfede.lyricsmod.compat;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Fino a 26.3 l'HUD riceve anche il DeltaTracker. */
public abstract class CompatHud implements HudElement {
    protected abstract void draw(GuiGraphicsExtractor graphics);

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        draw(graphics);
    }
}
