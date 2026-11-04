package dev.numbfede.lyricsmod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Da 26.2 l'apertura delle schermate è passata da Minecraft a Gui. */
public final class ScreenOpener {
    private ScreenOpener() {
    }

    public static void open(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }
}
