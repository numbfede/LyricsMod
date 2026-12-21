package dev.numbfede.lyricsmod.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Fino a 26.3 mouse e partial tick arrivano come parametri. */
public abstract class CompatScreen extends Screen {
    protected CompatScreen(Component title) {
        super(title);
    }

    protected abstract void drawBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a);

    protected abstract void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a);

    @Override
    public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        drawBackground(graphics, mouseX, mouseY, a);
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        draw(graphics, mouseX, mouseY, a);
    }
}
