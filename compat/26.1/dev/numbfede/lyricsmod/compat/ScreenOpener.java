package dev.numbfede.lyricsmod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class ScreenOpener {
    private ScreenOpener() {
    }

    public static void open(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }
}
