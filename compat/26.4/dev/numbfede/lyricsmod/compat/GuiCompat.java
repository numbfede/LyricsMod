package dev.numbfede.lyricsmod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.HashMap;
import java.util.Map;

/** Texture dinamiche, blit e suono dei pulsanti da 26.4 (TextureProvider al posto di DynamicTexture). */
public final class GuiCompat {
    private static final Map<Identifier, TextureResources> TEXTURES = new HashMap<>();

    private GuiCompat() {
    }

    public static void blitTextured(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, float u, float v,
                                    int width, int height, int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
        graphics.blit(GuiPipeline.TEXTURED, texture, x, y, u, v, width, height, regionWidth, regionHeight, textureWidth, textureHeight);
    }

    /** Carica l'immagine sulla GPU e la registra; l'immagine viene chiusa, come faceva DynamicTexture. */
    public static void registerImage(Identifier id, String name, NativeImage image) {
        try (image) {
            TextureResources texture = TextureResources.from2dImage(() -> name, image);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
            TEXTURES.put(id, texture);
        }
    }

    public static void releaseImage(Identifier id) {
        Minecraft.getInstance().getTextureManager().release(id);
        TextureResources texture = TEXTURES.remove(id);
        if (texture != null) {
            texture.close();
        }
    }

    public static void clickSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }
}
