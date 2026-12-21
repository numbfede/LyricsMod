package dev.numbfede.lyricsmod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/** Quello che serve al renderer dal contesto di Fabric (LevelRenderContext fino a 26.3, LevelSubmitContext da 26.4). */
public record LevelView(CameraRenderState camera, PoseStack pose, SubmitNodeCollector collector) {
}
