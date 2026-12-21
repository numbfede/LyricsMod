package dev.numbfede.lyricsmod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/** Texture dinamiche, blit e suono dei pulsanti fino a 26.3. */
public final class GuiCompat {
    private GuiCompat() {
    }

    public static void blitTextured(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, float u, float v,
                                    int width, int height, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, regionWidth, regionHeight, textureWidth, textureHeight);
    }

    /** Registra l'immagine come texture; l'immagine passa alla texture. */
    public static void registerImage(Identifier id, String name, NativeImage image) {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> name, image));
    }

    public static void releaseImage(Identifier id) {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    public static void clickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
    }
}
