package dev.numbfede.lyricsmod;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.numbfede.lyricsmod.media.MediaWatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

final class LyricsCommands {
    private LyricsCommands() {
    }

    static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, LyricsEngine engine, LyricsConfig config, LyricsRenderer renderer, Runnable openMenu) {
        dispatcher.register(ClientCommands.literal("lyrics")
                .executes(context -> status(context, engine, config))
                .then(ClientCommands.literal("menu").executes(context -> {
                    openMenu.run();
                    return 1;
                }))
                .then(ClientCommands.literal("debug").executes(context -> {
                    context.getSource().sendFeedback(Component.literal("enabled=" + config.enabled + " mode=" + config.mode
                            + " layout=" + config.layout + " showInCinematics=" + config.showInCinematics));
                    context.getSource().sendFeedback(Component.literal(engine.debugLine()));
                    context.getSource().sendFeedback(Component.literal(renderer.debugLine()));
                    return 1;
                }))
                .then(ClientCommands.literal("on").executes(context -> {
                    config.enabled = true;
                    renderer.resetAnchor();
                    return saved(context, config, Component.translatable("numbfedelyrics.command.on"));
                }))
                .then(ClientCommands.literal("off").executes(context -> {
                    config.enabled = false;
                    return saved(context, config, Component.translatable("numbfedelyrics.command.off"));
                }))
                .then(ClientCommands.literal("reload").executes(context -> {
                    engine.reload();
                    renderer.resetAnchor();
                    context.getSource().sendFeedback(Component.translatable("numbfedelyrics.command.reload"));
                    return 1;
                }))
                .then(ClientCommands.literal("demo").executes(context -> {
                    engine.startDemo();
                    renderer.resetAnchor();
                    context.getSource().sendFeedback(Component.translatable("numbfedelyrics.command.demo"));
                    return 1;
                }))
                .then(ClientCommands.literal("offset")
                        .then(ClientCommands.argument("ms", IntegerArgumentType.integer(-10000, 10000)).executes(context -> {
                            config.offsetMs = IntegerArgumentType.getInteger(context, "ms");
                            return saved(context, config, Component.translatable("numbfedelyrics.command.offset", config.offsetMs));
                        }))));
    }

    private static int status(CommandContext<FabricClientCommandSource> context, LyricsEngine engine, LyricsConfig config) {
        FabricClientCommandSource source = context.getSource();
        if (!MediaWatcher.isSupported()) {
            source.sendError(Component.translatable("numbfedelyrics.status.windows_only"));
            return 0;
        }
        source.sendFeedback(Component.translatable(config.enabled ? "numbfedelyrics.command.prefix_on" : "numbfedelyrics.command.prefix_off")
                .append(engine.statusLine()));
        return 1;
    }

    private static int saved(CommandContext<FabricClientCommandSource> context, LyricsConfig config, Component message) {
        config.save();
        context.getSource().sendFeedback(message);
        return 1;
    }
}
