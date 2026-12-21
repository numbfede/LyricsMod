package dev.numbfede.lyricsmod.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Da 26.4 mouse e partial tick si leggono dal GuiGraphicsExtractor. */
public abstract class CompatScreen extends Screen {
    protected CompatScreen(Component title) {
        super(title);
    }

    protected abstract void drawBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a);

    protected abstract void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a);

    @Override
    public final void extractBackground(GuiGraphicsExtractor graphics) {
        drawBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics) {
        draw(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }
}
