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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LyricsMod implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private volatile boolean menuRequested;

    @Override
    public void onInitializeClient() {
        Path dataDir = dataDir();
        LyricsConfig config = LyricsConfig.load();
        LyricsEngine engine = new LyricsEngine(config, dataDir);

        CinematicDetector cinematic = new CinematicDetector();
        CombatTracker combat = new CombatTracker();
        combat.register();
        LyricsRenderer renderer = new LyricsRenderer(engine, config, cinematic, combat);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> renderer.render(
                new LevelView(context.levelState().cameraRenderState, context.poseStack(), context.submitNodeCollector())));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("numbfedelyrics", "lyrics"), new LyricsHud(engine, config, cinematic));
        CoverArt cover = new CoverArt(dataDir.resolve("cover.img"));
        NowPlayingHud widget = new NowPlayingHud(engine, config, cinematic, cover);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("numbfedelyrics", "now_playing"), widget);

        KeyMapping menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.numbfedelyrics.menu", InputConstants.KEY_K, KeyMapping.Category.MISC));

        // Il comando va eseguito dalla chat, che si chiude subito dopo: il menu si apre al tick seguente.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                LyricsCommands.register(dispatcher, engine, config, renderer, () -> menuRequested = true));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                menuRequested = true;
            }
            if (menuRequested) {
                menuRequested = false;
                ScreenOpener.open(new LyricsScreen(engine, config, widget));
            }
        });

        new MediaWatcher(dataDir, state -> {
            engine.onMedia(state);
            cover.onMedia(state);
        }).start();
    }

    /**
     * Cartella dei dati: testi locali, cache e script. Chi arriva dalla 1.6, quando la mod si chiamava
     * LyricsMod, ritrova i suoi testi salvati a mano perché la vecchia cartella viene spostata.
     */
    private static Path dataDir() {
        Path config = FabricLoader.getInstance().getConfigDir();
        Path current = config.resolve("numbfedelyrics");
        Path old = config.resolve("lyricsmod");
        if (!Files.exists(current) && Files.isDirectory(old)) {
            try {
                Files.move(old, current);
                LOGGER.info("Data folder moved from config/lyricsmod to config/numbfedelyrics");
            } catch (IOException e) {
                LOGGER.warn("Could not move the old data folder: {}", e.toString());
            }
        }
        return current;
    }
}
