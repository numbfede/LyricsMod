package dev.numbfede.lyricsmod;

import com.mojang.blaze3d.platform.InputConstants;
import dev.numbfede.lyricsmod.compat.ScreenOpener;
import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.media.MediaWatcher;
import dev.numbfede.lyricsmod.ui.LyricsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import java.nio.file.Path;

public final class LyricsMod implements ClientModInitializer {
    private volatile boolean menuRequested;

    @Override
    public void onInitializeClient() {
        Path dataDir = FabricLoader.getInstance().getConfigDir().resolve("lyricsmod");
        LyricsConfig config = LyricsConfig.load();
        LyricsEngine engine = new LyricsEngine(config, dataDir);

        CinematicDetector cinematic = new CinematicDetector();
        LyricsRenderer renderer = new LyricsRenderer(engine, config, cinematic);
        LevelRenderEvents.COLLECT_SUBMITS.register(renderer::render);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("lyricsmod", "lyrics"), new LyricsHud(engine, config, cinematic));

        KeyMapping menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.lyricsmod.menu", InputConstants.KEY_K, KeyMapping.Category.MISC));

        // Il comando va eseguito dalla chat, che si chiude subito dopo: il menu si apre al tick seguente.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                LyricsCommands.register(dispatcher, engine, config, renderer, () -> menuRequested = true));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                menuRequested = true;
            }
            if (menuRequested) {
                menuRequested = false;
                ScreenOpener.open(new LyricsScreen(engine, config));
            }
        });

        new MediaWatcher(dataDir, engine::onMedia).start();
    }
}
