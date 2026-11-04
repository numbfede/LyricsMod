package dev.numbfede.lyricsmod;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.numbfede.lyricsmod.core.CinematicDepth;
import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Modalità "nel mondo": il testo fluttua davanti al giocatore, solo lato client. */
public final class LyricsRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("lyricsmod");
    private static final float BASE_SCALE = 0.03f;
    private static final int MAX_ROW_WIDTH = 200;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int OUTLINE = 0xFF000000;
    private static final float FOLLOW_SPEED = 3.5f;
    private static final float FALLBACK_VISIBLE_WIDTH_PER_BLOCK = 2.5f;
    private static final float FALLBACK_VISIBLE_HEIGHT_PER_BLOCK = 1.4f;
    private static final double SNAP_DISTANCE = 30;
    private static final long CINEMATIC_LOG_INTERVAL_MS = 5000;
    private static final float REFERENCE_DISTANCE = 6f;
    private static final float CINEMATIC_DEPTH_SPEED = 3f;
    private static final float CINEMATIC_AREA_WIDTH = 0.70f;
    private static final float CINEMATIC_AREA_HEIGHT = 0.60f;
    private static final float NO_CROSSHAIR = 1_000_000f;

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final CinematicDetector cinematic;
    private boolean cinematicLogged;
    private long lastCinematicLogMs;
    private float cinematicDepth = Float.NaN;
    private long lastDepthNanos;
    private volatile int lastDrawnWords;
    private volatile double lastAnchorDistance = -1;
    private Vec3 anchor;
    private long lastFrameNanos;

    public LyricsRenderer(LyricsEngine engine, LyricsConfig config, CinematicDetector cinematic) {
        this.engine = engine;
        this.config = config;
        this.cinematic = cinematic;
    }

    public void render(LevelRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }

        CameraRenderState camera = context.levelState().cameraRenderState;
        boolean inCinematic = cinematic.update(camera.yRot, camera.xRot,
                minecraft.player.getYRot(), minecraft.player.getXRot(),
                camera.pos.distanceTo(minecraft.player.getEyePosition()),
                minecraft.getCameraEntity() == minecraft.player,
                System.currentTimeMillis());
        if (inCinematic != cinematicLogged) {
            cinematicLogged = inCinematic;
            LOGGER.info("Cinematic camera {}", inCinematic ? "detected" : "ended");
        }

        if (inCinematic) {
            logCinematic(camera, minecraft.player.getYRot(), minecraft.player.getXRot(), camera.pos.distanceTo(minecraft.player.getEyePosition()));
        }

        // In cinematica si disegna sempre nel mondo: l'HUD potrebbe essere nascosto dalla camera.
        boolean visible = inCinematic ? config.showInCinematics : config.mode == DisplayOptions.Mode.WORLD;
        if (!inCinematic) {
            cinematicDepth = Float.NaN;
        }
        if (!config.enabled || !visible) {
            return;
        }
        float distance = inCinematic ? updateCinematicDepth(camera, minecraft.player.getEyePosition()) : config.distance;
        float height = inCinematic ? 0f : config.height;
        updateAnchor(camera, inCinematic, distance, height);

        lastDrawnWords = 0;
        lastAnchorDistance = anchor == null ? -1 : Math.round(anchor.distanceTo(camera.pos) * 10) / 10.0;
        LyricsTimeline.Frame frame = engine.frame();
        if (frame == null || frame.revealedWords() == 0) {
            return;
        }

        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate(anchor.x - camera.pos.x, anchor.y - camera.pos.y, anchor.z - camera.pos.z);
        pose.mulPose(new Matrix4f().rotation(viewOrientation(camera)));

        // Dimensioni reali della visuale alla distanza del testo, ricavate da FOV e proporzioni.
        boolean scattered = config.layout == DisplayOptions.Layout.SCATTER;
        float visibleWidth = visibleSize(camera.projectionMatrix.m00(), FALLBACK_VISIBLE_WIDTH_PER_BLOCK) * distance;
        float visibleHeight = visibleSize(camera.projectionMatrix.m11(), FALLBACK_VISIBLE_HEIGHT_PER_BLOCK) * distance;
        float offsetX = scattered && !inCinematic ? config.spreadX * visibleWidth : 0f;
        float offsetY = scattered && !inCinematic ? config.spreadY * visibleHeight : 0f;
        pose.translate(offsetX, offsetY, 0f);

        pose.mulPose(new Matrix4f().rotationXYZ(
                (float) Math.toRadians(config.tiltX),
                (float) Math.toRadians(config.tiltY),
                (float) Math.toRadians(config.tiltZ)));
        // Più vicino alla camera il testo va rimpicciolito per restare della stessa grandezza a schermo.
        float scale = BASE_SCALE * config.scale * (inCinematic ? distance / REFERENCE_DISTANCE : 1f);
        pose.scale(scale, -scale, scale);

        Font font = minecraft.font;
        SubmitNodeCollector collector = context.submitNodeCollector();
        // In cinematica il testo deve poter passare dietro a personaggio e scena.
        Font.DisplayMode mode = config.seeThrough && !inCinematic ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;

        long timeMs = System.currentTimeMillis();
        List<LyricsPainter.PlacedWord> words;
        if (inCinematic) {
            words = LyricsPainter.paintScattered(font, config, frame, visibleWidth * CINEMATIC_AREA_WIDTH / scale,
                    visibleHeight * CINEMATIC_AREA_HEIGHT / scale, NO_CROSSHAIR, NO_CROSSHAIR, timeMs);
        } else if (scattered) {
            // Percentuali della visuale, quindi la stessa parte di schermo a ogni distanza e FOV.
            float areaWidth = visibleWidth * config.spreadWidth / scale;
            float areaHeight = visibleHeight * config.spreadHeight / scale;
            words = LyricsPainter.paintScattered(font, config, frame, areaWidth, areaHeight, -offsetX / scale, (offsetY + config.height) / scale, timeMs);
        } else {
            words = LyricsPainter.paint(font, config, frame, MAX_ROW_WIDTH, config.showPrevious, timeMs);
        }
        lastDrawnWords = words.size();
        for (LyricsPainter.PlacedWord word : words) {
            pose.pushPose();
            pose.translate(word.centerX(), word.centerY(), 0f);
            pose.mulPose(new Matrix4f().rotationZ((float) Math.toRadians(word.rotationDeg())));
            pose.scale(word.scale(), word.scale(), word.scale());
            collector.submitText(pose, -word.width() / 2f, word.textY(), word.text(), !config.outline, mode, FULL_BRIGHT, word.argb(), 0,
                    // Il contorno ha la stessa trasparenza della parola: opaco, durante la comparsa si vedeva una macchia nera.
                    config.outline ? word.argb() & OUTLINE : 0);
            pose.popPose();
        }
        pose.popPose();
    }

    /**
     * Rotazione reale della visuale, presa dalla matrice con cui il gioco disegna il mondo.
     * Una camera cinematica può aggiornare questa matrice senza che {@code orientation} la segua:
     * in quel caso il testo finirebbe fuori inquadratura e di sbieco.
     */
    private static Quaternionf viewOrientation(CameraRenderState camera) {
        Quaternionf rotation = new Matrix4f(camera.viewRotationMatrix).getNormalizedRotation(new Quaternionf()).conjugate();
        boolean valid = Float.isFinite(rotation.x) && Float.isFinite(rotation.y) && Float.isFinite(rotation.z) && Float.isFinite(rotation.w)
                && rotation.lengthSquared() > 0.5f;
        return valid ? rotation : new Quaternionf(camera.orientation);
    }

    /** Nel log dell'istanza: serve a capire come si comporta una camera cinematica. */
    private void logCinematic(CameraRenderState camera, float playerYaw, float playerPitch, double distance) {
        long now = System.currentTimeMillis();
        if (now - lastCinematicLogMs < CINEMATIC_LOG_INTERVAL_MS) {
            return;
        }
        lastCinematicLogMs = now;
        Quaternionf view = viewOrientation(camera);
        Quaternionf reported = new Quaternionf(camera.orientation);
        float dot = Math.abs(view.x * reported.x + view.y * reported.y + view.z * reported.z + view.w * reported.w);
        double mismatch = Math.toDegrees(2 * Math.acos(Math.min(1f, dot)));
        LOGGER.info("Cinematic: orientation mismatch {} deg", String.format(java.util.Locale.ROOT,
                "%.1f, camera %.1f/%.1f, player %.1f/%.1f, distance %.1f, projection %.2f/%.2f/%.2f/%.2f, tilt %.0f/%.0f/%.0f, depth %.1f",
                mismatch, camera.yRot, camera.xRot, playerYaw, playerPitch, distance,
                camera.projectionMatrix.m00(), camera.projectionMatrix.m11(),
                camera.projectionMatrix.m01(), camera.projectionMatrix.m10(), config.tiltX, config.tiltY, config.tiltZ, cinematicDepth));
    }

    /** Distanza del testo in cinematica, che cambia gradualmente per non far saltare le parole. */
    private float updateCinematicDepth(CameraRenderState camera, Vec3 playerEye) {
        Vector3f forward = new Vector3f(0, 0, -1).rotate(viewOrientation(camera));
        float playerDepth = (float) ((playerEye.x - camera.pos.x) * forward.x
                + (playerEye.y - camera.pos.y) * forward.y
                + (playerEye.z - camera.pos.z) * forward.z);
        float target = CinematicDepth.target(config.distance, playerDepth);

        long now = System.nanoTime();
        if (Float.isNaN(cinematicDepth) || !Float.isFinite(target)) {
            cinematicDepth = Float.isFinite(target) ? target : config.distance;
        } else {
            float delta = Math.min(0.25f, (now - lastDepthNanos) / 1_000_000_000f);
            cinematicDepth += (target - cinematicDepth) * (float) (1 - Math.exp(-CINEMATIC_DEPTH_SPEED * delta));
        }
        lastDepthNanos = now;
        return cinematicDepth;
    }

    /** Da un elemento della matrice di proiezione alla dimensione visibile per blocco di distanza. */
    private static float visibleSize(float projectionFactor, float fallback) {
        return projectionFactor > 0.05f && projectionFactor < 20f ? 2f / projectionFactor : fallback;
    }

    private static boolean isFinite(Vec3 point) {
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    /** Riaggancia il testo alla visuale al prossimo frame. */
    public void resetAnchor() {
        anchor = null;
    }

    /** Stato del disegno per {@code /lyrics debug}. */
    public String debugLine() {
        return "cinematic=" + cinematic.isActive() + " anchorOk=" + (anchor != null && isFinite(anchor))
                + " distanceFromCamera=" + lastAnchorDistance + " drewWords=" + lastDrawnWords;
    }

    /** Il punto segue lo sguardo con un leggero ritardo, così il testo sembra stare nel mondo. */
    private void updateAnchor(CameraRenderState camera, boolean inCinematic, float distance, float height) {
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0 ? 0 : Math.min(0.25f, (now - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = now;

        Quaternionf orientation = viewOrientation(camera);
        Vector3f forward = new Vector3f(0, 0, -1).rotate(orientation);
        Vec3 target;
        if (config.followVertical || inCinematic) {
            Vector3f up = new Vector3f(0, 1, 0).rotate(orientation);
            target = camera.pos.add(
                    forward.x * distance + up.x * height,
                    forward.y * distance + up.y * height,
                    forward.z * distance + up.z * height);
        } else {
            double horizontal = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
            if (horizontal < 0.05) {
                if (anchor == null) {
                    anchor = camera.pos.add(0, height, 0);
                }
                return; // Sguardo quasi verticale: direzione orizzontale non affidabile.
            }
            target = camera.pos.add(
                    forward.x / horizontal * distance,
                    height,
                    forward.z / horizontal * distance);
        }

        // La camera cinematica si muove da sola: il ritardo farebbe ondeggiare il testo.
        if (!isFinite(target)) {
            return; // Un frame con una camera non valida non deve sporcare la posizione.
        }
        // Se il punto diventa non valido non si riprenderebbe più da solo: va riagganciato.
        if (inCinematic || anchor == null || !isFinite(anchor) || anchor.distanceTo(target) > SNAP_DISTANCE) {
            anchor = target;
            return;
        }
        double blend = 1 - Math.exp(-FOLLOW_SPEED * delta);
        anchor = anchor.add(target.subtract(anchor).scale(blend));
    }
}
