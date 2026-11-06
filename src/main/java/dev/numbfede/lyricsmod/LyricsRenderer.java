package dev.numbfede.lyricsmod;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.numbfede.lyricsmod.core.CinematicDepth;
import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import dev.numbfede.lyricsmod.core.SmartDepth;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Modalità "nel mondo", solo lato client. Le parole possono seguire la visuale, restare ferme nel
 * mondo, stare sul pavimento o, in combattimento, girare attorno all'avversario.
 */
public final class LyricsRenderer {
    private static final Logger LOGGER = LoggerFactory.getLogger("numbfedelyrics");
    private static final float BASE_SCALE = 0.03f;
    private static final int MAX_ROW_WIDTH = 200;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int OUTLINE = 0xFF000000;
    /** Ritardo dello sguardo: più alto, più il testo è "attaccato" alla visuale. */
    private static final float FOLLOW_SPEED = 3.5f;
    private static final float BATTLE_FOLLOW_SPEED = 12f;
    private static final float FALLBACK_VISIBLE_WIDTH_PER_BLOCK = 2.5f;
    private static final float FALLBACK_VISIBLE_HEIGHT_PER_BLOCK = 1.4f;
    private static final double SNAP_DISTANCE = 30;
    private static final double PLACED_FORGET_DISTANCE = 48;
    private static final float SNAP_ANGLE_DOT = 0.35f;
    private static final long CINEMATIC_LOG_INTERVAL_MS = 5000;
    private static final float REFERENCE_DISTANCE = 6f;
    private static final float CINEMATIC_DEPTH_SPEED = 3f;
    private static final float CINEMATIC_AREA_WIDTH = 0.70f;
    private static final float CINEMATIC_AREA_HEIGHT = 0.60f;
    private static final float NO_CROSSHAIR = 1_000_000f;
    private static final int BATTLE_MAX_WORDS = 6;
    private static final int MAX_OBSTACLES = 48;
    private static final float FLOOR_LIFT = 0.02f;
    private static final Vector3f WORLD_UP = new Vector3f(0, 1, 0);

    private enum Placement { IDLE, FOLLOW, CINEMATIC, WORLD, FLOOR, BATTLE }

    private final LyricsEngine engine;
    private final LyricsConfig config;
    private final CinematicDetector cinematic;
    private final CombatTracker combat;
    private boolean cinematicLogged;
    private long lastCinematicLogMs;
    private float cinematicDepth = Float.NaN;
    private long lastDepthNanos;
    private volatile int lastDrawnWords;
    private volatile double lastAnchorDistance = -1;
    private volatile Placement lastPlacement = Placement.IDLE;
    private long lastFrameNanos;

    /** Segui la visuale senza "tieni il passo": punto nel mondo che insegue lo sguardo. */
    private Vec3 anchor;
    /** Segui la visuale con "tieni il passo": solo la rotazione insegue lo sguardo. */
    private Quaternionf followRotation;

    /** Parole ferme nel mondo o sul pavimento: punto e rotazione del gruppo corrente. */
    private long placedKey = Long.MIN_VALUE;
    private Vec3 placedAnchor;
    private Quaternionf placedRotation;

    private Vec3 battleCenter;
    private int battleTargetId = -1;

    /** Avvicinamento di ogni parola per il posizionamento intelligente, per gruppo. */
    private final Map<Integer, Float> pull = new HashMap<>();
    private long pullKey = Long.MIN_VALUE;

    public LyricsRenderer(LyricsEngine engine, LyricsConfig config, CinematicDetector cinematic, CombatTracker combat) {
        this.engine = engine;
        this.config = config;
        this.cinematic = cinematic;
        this.combat = combat;
    }

    public void render(LevelRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }

        CameraRenderState camera = context.levelState().cameraRenderState;
        Vec3 playerEye = minecraft.player.getEyePosition();
        boolean inCinematic = cinematic.update(camera.yRot, camera.xRot,
                minecraft.player.getYRot(), minecraft.player.getXRot(),
                camera.pos.distanceTo(playerEye),
                minecraft.getCameraEntity() == minecraft.player,
                System.currentTimeMillis());
        if (inCinematic != cinematicLogged) {
            cinematicLogged = inCinematic;
            LOGGER.info("Cinematic camera {}", inCinematic ? "detected" : "ended");
        }
        if (inCinematic) {
            logCinematic(camera, minecraft.player.getYRot(), minecraft.player.getXRot(), camera.pos.distanceTo(playerEye));
        } else {
            cinematicDepth = Float.NaN;
        }
        float delta = frameDelta();

        // In cinematica si disegna sempre nel mondo: l'HUD potrebbe essere nascosto dalla camera.
        boolean visible = inCinematic ? config.showInCinematics : config.mode == DisplayOptions.Mode.WORLD;
        lastDrawnWords = 0;
        if (!config.enabled || !visible) {
            lastPlacement = Placement.IDLE;
            return;
        }
        LyricsTimeline.Frame frame = engine.frame();
        if (frame == null || frame.revealedWords() == 0) {
            lastPlacement = Placement.IDLE;
            return;
        }

        Quaternionf view = viewOrientation(camera);
        LivingEntity target = !inCinematic && config.battleWords ? combat.target(minecraft) : null;
        if (target != null) {
            renderBattle(context, minecraft, camera, view, target, frame, delta);
            return;
        }
        battleCenter = null;
        battleTargetId = -1;

        if (inCinematic) {
            renderFollow(context, minecraft, camera, view, frame, delta, true, playerEye);
        } else {
            switch (config.anchor) {
                case WORLD -> renderPlaced(context, minecraft, camera, view, frame, delta, false);
                case FLOOR -> renderPlaced(context, minecraft, camera, view, frame, delta, true);
                default -> renderFollow(context, minecraft, camera, view, frame, delta, false, playerEye);
            }
        }
    }

    /** Il testo davanti agli occhi: la modalità classica, e quella usata in cinematica. */
    private void renderFollow(LevelRenderContext context, Minecraft minecraft, CameraRenderState camera, Quaternionf view,
                              LyricsTimeline.Frame frame, float delta, boolean inCinematic, Vec3 playerEye) {
        lastPlacement = inCinematic ? Placement.CINEMATIC : Placement.FOLLOW;
        placedKey = Long.MIN_VALUE;
        float distance;
        if (inCinematic) {
            distance = updateCinematicDepth(camera, view, playerEye);
        } else if (!minecraft.options.getCameraType().isFirstPerson()) {
            // In terza persona il testo non deve tagliare il corpo: gli passa davanti o dietro.
            distance = CinematicDepth.target(config.distance, depthAlong(view, camera.pos, playerEye));
        } else {
            distance = config.distance;
        }
        float height = inCinematic ? 0f : config.height;
        Vector3f origin = followOrigin(camera, view, inCinematic, distance, height, delta);
        if (origin == null) {
            return;
        }
        lastAnchorDistance = Math.round(origin.length() * 10) / 10.0;

        // Dimensioni reali della visuale alla distanza del testo, ricavate da FOV e proporzioni.
        boolean scattered = config.layout == DisplayOptions.Layout.SCATTER;
        float visibleWidth = visibleSize(camera.projectionMatrix.m00(), FALLBACK_VISIBLE_WIDTH_PER_BLOCK) * distance;
        float visibleHeight = visibleSize(camera.projectionMatrix.m11(), FALLBACK_VISIBLE_HEIGHT_PER_BLOCK) * distance;
        float offsetX = scattered && !inCinematic ? config.spreadX * visibleWidth : 0f;
        float offsetY = scattered && !inCinematic ? config.spreadY * visibleHeight : 0f;
        // Più vicino alla camera il testo va rimpicciolito per restare della stessa grandezza a schermo.
        float scale = BASE_SCALE * config.scale * (inCinematic ? distance / REFERENCE_DISTANCE : 1f);

        Font font = minecraft.font;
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

        // In cinematica il testo deve poter passare dietro a personaggio e scena.
        Font.DisplayMode mode = config.seeThrough && !inCinematic ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        boolean smart = config.smartPlacement && !inCinematic;
        emit(context, minecraft, camera.pos, words, origin, view, new Vector3f(offsetX, offsetY, 0f), tilt(), scale, mode,
                smart, LyricsPainter.groupKey(config, frame), delta);
    }

    /** Punto del testo rispetto alla camera. Null se la camera non è utilizzabile in questo frame. */
    private Vector3f followOrigin(CameraRenderState camera, Quaternionf view, boolean inCinematic, float distance, float height, float delta) {
        if (inCinematic) {
            // La camera cinematica si muove da sola: un ritardo farebbe ondeggiare il testo.
            anchor = null;
            followRotation = null;
            return new Vector3f(0f, height, -distance).rotate(view);
        }
        if (config.keepUp) {
            anchor = null;
            Quaternionf target = config.followVertical ? new Quaternionf(view) : yawOnly(view);
            if (followRotation == null || !finite(followRotation) || Math.abs(followRotation.dot(target)) < SNAP_ANGLE_DOT) {
                followRotation = target;
            } else {
                float blend = (float) (1 - Math.exp(-FOLLOW_SPEED * delta));
                followRotation.slerp(target, blend).normalize();
            }
            Vector3f origin = config.followVertical
                    ? new Vector3f(0f, height, -distance).rotate(followRotation)
                    : new Vector3f(0f, 0f, -distance).rotate(followRotation).add(0f, height, 0f);
            return finite(origin) ? origin : null;
        }
        followRotation = null;
        updateAnchor(camera, view, distance, height, delta);
        if (anchor == null) {
            return null;
        }
        return new Vector3f((float) (anchor.x - camera.pos.x), (float) (anchor.y - camera.pos.y), (float) (anchor.z - camera.pos.z));
    }

    /** Parole che restano dove sono comparse: in piedi davanti a te, oppure stese sul pavimento. */
    private void renderPlaced(LevelRenderContext context, Minecraft minecraft, CameraRenderState camera, Quaternionf view,
                              LyricsTimeline.Frame frame, float delta, boolean floor) {
        lastPlacement = floor ? Placement.FLOOR : Placement.WORLD;
        anchor = null;
        followRotation = null;
        long key = LyricsPainter.groupKey(config, frame);
        Vector3f forward = horizontalForward(view);
        if (key != placedKey || placedAnchor == null || placedAnchor.distanceTo(camera.pos) > PLACED_FORGET_DISTANCE) {
            if (forward == null) {
                if (placedAnchor == null) {
                    return; // Sguardo verticale: si aspetta una direzione affidabile.
                }
            } else {
                placedKey = key;
                place(minecraft, camera.pos, forward, floor);
            }
        }
        if (placedAnchor == null) {
            return;
        }

        Quaternionf rotation = placedRotation;
        if (!floor && config.faceCamera) {
            Vector3f front = new Vector3f((float) (camera.pos.x - placedAnchor.x), 0f, (float) (camera.pos.z - placedAnchor.z));
            if (front.lengthSquared() > 0.01f) {
                front.normalize();
                rotation = basis(new Vector3f(WORLD_UP).cross(front), new Vector3f(WORLD_UP), front);
            }
        }
        Vector3f origin = new Vector3f((float) (placedAnchor.x - camera.pos.x), (float) (placedAnchor.y - camera.pos.y),
                (float) (placedAnchor.z - camera.pos.z));
        lastAnchorDistance = Math.round(origin.length() * 10) / 10.0;

        float distance = config.distance;
        float scale = BASE_SCALE * config.scale;
        Font font = minecraft.font;
        long timeMs = System.currentTimeMillis();
        List<LyricsPainter.PlacedWord> words;
        if (floor) {
            // Sul pavimento l'area è un tappeto davanti ai piedi: largo come la vista, profondo meno.
            words = LyricsPainter.paintScattered(font, config, frame, distance * 1.1f / scale, distance * 0.7f / scale,
                    NO_CROSSHAIR, NO_CROSSHAIR, timeMs);
        } else if (config.layout == DisplayOptions.Layout.SCATTER) {
            float visibleWidth = visibleSize(camera.projectionMatrix.m00(), FALLBACK_VISIBLE_WIDTH_PER_BLOCK) * distance;
            float visibleHeight = visibleSize(camera.projectionMatrix.m11(), FALLBACK_VISIBLE_HEIGHT_PER_BLOCK) * distance;
            words = LyricsPainter.paintScattered(font, config, frame, visibleWidth * config.spreadWidth / scale,
                    visibleHeight * config.spreadHeight / scale, NO_CROSSHAIR, NO_CROSSHAIR, timeMs);
        } else {
            words = LyricsPainter.paint(font, config, frame, MAX_ROW_WIDTH, config.showPrevious, timeMs);
        }

        Font.DisplayMode mode = floor ? Font.DisplayMode.POLYGON_OFFSET
                : config.seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        emit(context, minecraft, camera.pos, words, origin, rotation, new Vector3f(), floor ? new Quaternionf() : tilt(), scale, mode,
                !floor && config.smartPlacement, key, delta);
    }

    /** Sceglie dove far comparire un nuovo gruppo di parole fisse. */
    private void place(Minecraft minecraft, Vec3 cameraPos, Vector3f forward, boolean floor) {
        Vector3f right = new Vector3f(forward).cross(WORLD_UP).normalize();
        if (!floor) {
            placedAnchor = cameraPos.add(forward.x * config.distance, config.height, forward.z * config.distance);
            placedRotation = basis(right, new Vector3f(WORLD_UP), new Vector3f(forward).negate());
            return;
        }
        double ahead = config.distance * 0.8;
        Vec3 above = cameraPos.add(forward.x * ahead, 0, forward.z * ahead);
        double floorY = minecraft.player.getY();
        BlockHitResult hit = minecraft.level.clip(new ClipContext(above, above.add(0, -12, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player));
        // Se il punto davanti è dentro un muro il raggio colpisce subito: si usa l'altezza dei piedi.
        if (hit.getType() == HitResult.Type.BLOCK && above.y - hit.getLocation().y > 0.1) {
            floorY = hit.getLocation().y;
        }
        placedAnchor = new Vec3(above.x, floorY + FLOOR_LIFT, above.z);
        // Stese a terra: il fronte guarda in alto e la parte alta del testo punta lontano da te.
        placedRotation = basis(right, new Vector3f(forward), new Vector3f(WORLD_UP));
    }

    /** Combattimento: le parole formano un arco sopra l'avversario e si girano verso di te. */
    private void renderBattle(LevelRenderContext context, Minecraft minecraft, CameraRenderState camera, Quaternionf view,
                              LivingEntity target, LyricsTimeline.Frame frame, float delta) {
        lastPlacement = Placement.BATTLE;
        float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 feet = target.getPosition(partial);
        float height = target.getBbHeight();
        float width = target.getBbWidth();
        Vec3 center = feet.add(0, height * 0.5, 0);
        if (battleCenter == null || battleTargetId != target.getId() || battleCenter.distanceTo(center) > 6) {
            battleCenter = center;
            battleTargetId = target.getId();
        } else {
            double blend = 1 - Math.exp(-BATTLE_FOLLOW_SPEED * delta);
            battleCenter = battleCenter.add(center.subtract(battleCenter).scale(blend));
        }

        Vector3f front = new Vector3f((float) (camera.pos.x - battleCenter.x), 0f, (float) (camera.pos.z - battleCenter.z));
        if (front.lengthSquared() < 0.01f) {
            front = new Vector3f(0, 0, 1).rotate(view);
            front.y = 0;
        }
        if (front.lengthSquared() < 0.0001f) {
            return;
        }
        front.normalize();
        Quaternionf rotation = basis(new Vector3f(WORLD_UP).cross(front), new Vector3f(WORLD_UP), front);
        Vector3f origin = new Vector3f((float) (battleCenter.x - camera.pos.x), (float) (battleCenter.y - camera.pos.y),
                (float) (battleCenter.z - camera.pos.z));
        float cameraDistance = origin.length();
        lastAnchorDistance = Math.round(cameraDistance * 10) / 10.0;
        // Da lontano le parole crescono un po', così restano leggibili anche a qualche blocco.
        float scale = BASE_SCALE * config.scale * 0.85f * Math.max(0.5f, Math.min(3f, cameraDistance / REFERENCE_DISTANCE));
        float radiusX = Math.max(1.1f, width * 1.4f + 0.6f);
        float radiusY = height * 0.5f + 0.7f;

        List<LyricsPainter.PlacedWord> arc = LyricsPainter.paintBattle(minecraft.font, config, frame,
                Math.min(config.maxWords, BATTLE_MAX_WORDS), System.currentTimeMillis());
        List<LyricsPainter.PlacedWord> words = new ArrayList<>(arc.size());
        for (LyricsPainter.PlacedWord word : arc) {
            // Da unità dell'arco a unità del font, con l'asse verticale del testo rivolto verso il basso.
            words.add(new LyricsPainter.PlacedWord(word.text(), word.centerX() * radiusX / scale, -word.centerY() * radiusY / scale,
                    word.width(), word.textY(), word.scale(), word.rotationDeg(), word.argb(), word.wordIndex()));
        }
        Font.DisplayMode mode = config.seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
        emit(context, minecraft, camera.pos, words, origin, rotation, new Vector3f(), new Quaternionf(), scale, mode, false, 0, delta);
    }

    /**
     * Disegna un gruppo di parole. Ogni parola ha la sua posa, così il posizionamento intelligente
     * può avvicinarla alla camera senza spostarla a schermo.
     */
    private void emit(LevelRenderContext context, Minecraft minecraft, Vec3 cameraPos, List<LyricsPainter.PlacedWord> words,
                      Vector3f origin, Quaternionf rotation, Vector3f offset, Quaternionf tilt, float scale, Font.DisplayMode mode,
                      boolean smart, long groupKey, float delta) {
        if (smart && groupKey != pullKey) {
            pull.clear();
            pullKey = groupKey;
        }
        List<AABB> obstacles = smart ? obstacles(minecraft, cameraPos, origin.length() + 4f) : List.of();
        PoseStack pose = context.poseStack();
        SubmitNodeCollector collector = context.submitNodeCollector();
        Matrix4f orientation = new Matrix4f().rotation(new Quaternionf(rotation).mul(tilt));
        for (LyricsPainter.PlacedWord word : words) {
            Vector3f position = new Vector3f(word.centerX() * scale, -word.centerY() * scale, 0f)
                    .rotate(tilt).add(offset).rotate(rotation).add(origin);
            if (!finite(position)) {
                continue;
            }
            float factor = smart ? pullFactor(minecraft, cameraPos, position, word.wordIndex(), obstacles, delta) : 1f;
            float size = scale * factor;
            pose.pushPose();
            pose.translate(position.x * factor, position.y * factor, position.z * factor);
            pose.mulPose(orientation);
            pose.scale(size, -size, size);
            pose.mulPose(new Matrix4f().rotationZ((float) Math.toRadians(word.rotationDeg())));
            pose.scale(word.scale(), word.scale(), word.scale());
            collector.submitText(pose, -word.width() / 2f, word.textY(), word.text(), !config.outline, mode, FULL_BRIGHT, word.argb(), 0,
                    // Il contorno ha la stessa trasparenza della parola: opaco, durante la comparsa si vedeva una macchia nera.
                    config.outline ? word.argb() & OUTLINE : 0);
            pose.popPose();
        }
        lastDrawnWords = words.size();
    }

    /** Quanto avvicinare una parola perché non finisca dentro un blocco o un'entità. */
    private float pullFactor(Minecraft minecraft, Vec3 cameraPos, Vector3f relative, int wordIndex, List<AABB> obstacles, float delta) {
        float distance = relative.length();
        Vec3 to = cameraPos.add(relative.x, relative.y, relative.z);
        float hit = -1f;
        ClientLevel level = minecraft.level;
        BlockHitResult block = level.clip(new ClipContext(cameraPos, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player));
        if (block.getType() == HitResult.Type.BLOCK) {
            hit = (float) block.getLocation().distanceTo(cameraPos);
        }
        for (AABB box : obstacles) {
            Optional<Vec3> point = box.clip(cameraPos, to);
            if (point.isPresent()) {
                float value = (float) point.get().distanceTo(cameraPos);
                if (hit < 0 || value < hit) {
                    hit = value;
                }
            }
        }
        float target = SmartDepth.factor(hit, distance);
        Float current = pull.get(wordIndex);
        float value = current == null ? target : SmartDepth.approach(current, target, delta);
        pull.put(wordIndex, value);
        return value;
    }

    /** Creature vicine che possono stare tra la camera e il testo; il giocatore no, il testo gli passa attorno. */
    private static List<AABB> obstacles(Minecraft minecraft, Vec3 cameraPos, float range) {
        List<AABB> boxes = new ArrayList<>();
        double rangeSquared = (double) range * range;
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (boxes.size() >= MAX_OBSTACLES) {
                break;
            }
            if (!(entity instanceof LivingEntity) || entity == minecraft.player || entity == minecraft.getCameraEntity()
                    || entity.isSpectator() || entity.isInvisible()) {
                continue;
            }
            if (entity.position().distanceToSqr(cameraPos) > rangeSquared) {
                continue;
            }
            boxes.add(entity.getBoundingBox().inflate(0.2));
        }
        return boxes;
    }

    private Quaternionf tilt() {
        return new Quaternionf().rotationXYZ(
                (float) Math.toRadians(config.tiltX),
                (float) Math.toRadians(config.tiltY),
                (float) Math.toRadians(config.tiltZ));
    }

    /** Rotazione con gli assi dati: destra (X), alto del testo (Y) e lato visibile (Z). */
    private static Quaternionf basis(Vector3f right, Vector3f up, Vector3f front) {
        return new Quaternionf().setFromNormalized(new Matrix3f(right.normalize(), up.normalize(), front.normalize()));
    }

    /** Direzione dello sguardo sul piano orizzontale; null se si guarda quasi in verticale. */
    private static Vector3f horizontalForward(Quaternionf view) {
        Vector3f forward = new Vector3f(0, 0, -1).rotate(view);
        forward.y = 0;
        if (forward.lengthSquared() < 0.0025f) {
            return null;
        }
        return forward.normalize();
    }

    /** La sola rotazione orizzontale della visuale, per chi non vuole che il testo salga e scenda con lo sguardo. */
    private Quaternionf yawOnly(Quaternionf view) {
        Vector3f forward = horizontalForward(view);
        if (forward == null) {
            return followRotation != null ? new Quaternionf(followRotation) : new Quaternionf();
        }
        return new Quaternionf().rotationY((float) Math.atan2(-forward.x, -forward.z));
    }

    /**
     * Rotazione reale della visuale, presa dalla matrice con cui il gioco disegna il mondo.
     * Una camera cinematica può aggiornare questa matrice senza che {@code orientation} la segua:
     * in quel caso il testo finirebbe fuori inquadratura e di sbieco.
     */
    private static Quaternionf viewOrientation(CameraRenderState camera) {
        Quaternionf rotation = new Matrix4f(camera.viewRotationMatrix).getNormalizedRotation(new Quaternionf()).conjugate();
        boolean valid = finite(rotation) && rotation.lengthSquared() > 0.5f;
        return valid ? rotation : new Quaternionf(camera.orientation);
    }

    private static boolean finite(Quaternionf q) {
        return Float.isFinite(q.x) && Float.isFinite(q.y) && Float.isFinite(q.z) && Float.isFinite(q.w);
    }

    private static boolean finite(Vector3f v) {
        return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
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

    /** Distanza del giocatore lungo la direzione di vista, negativa se è dietro la camera. */
    private static float depthAlong(Quaternionf view, Vec3 cameraPos, Vec3 point) {
        Vector3f forward = new Vector3f(0, 0, -1).rotate(view);
        return (float) ((point.x - cameraPos.x) * forward.x + (point.y - cameraPos.y) * forward.y + (point.z - cameraPos.z) * forward.z);
    }

    /** Distanza del testo in cinematica, che cambia gradualmente per non far saltare le parole. */
    private float updateCinematicDepth(CameraRenderState camera, Quaternionf view, Vec3 playerEye) {
        float target = CinematicDepth.target(config.distance, depthAlong(view, camera.pos, playerEye));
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

    private float frameDelta() {
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0 ? 0 : Math.min(0.25f, (now - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = now;
        return delta;
    }

    /** Riaggancia il testo alla visuale al prossimo frame. */
    public void resetAnchor() {
        anchor = null;
        followRotation = null;
        placedAnchor = null;
        placedKey = Long.MIN_VALUE;
        battleCenter = null;
        pull.clear();
        pullKey = Long.MIN_VALUE;
        combat.clear();
    }

    /** Stato del disegno per {@code /lyrics debug}. */
    public String debugLine() {
        return "cinematic=" + cinematic.isActive() + " placement=" + lastPlacement
                + " distanceFromCamera=" + lastAnchorDistance + " drewWords=" + lastDrawnWords;
    }

    /** Senza "tieni il passo": il punto insegue lo sguardo nel mondo, con un leggero ritardo. */
    private void updateAnchor(CameraRenderState camera, Quaternionf orientation, float distance, float height, float delta) {
        Vector3f forward = new Vector3f(0, 0, -1).rotate(orientation);
        Vec3 target;
        if (config.followVertical) {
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

        if (!isFinite(target)) {
            return; // Un frame con una camera non valida non deve sporcare la posizione.
        }
        // Se il punto diventa non valido non si riprenderebbe più da solo: va riagganciato.
        if (anchor == null || !isFinite(anchor) || anchor.distanceTo(target) > SNAP_DISTANCE) {
            anchor = target;
            return;
        }
        double blend = 1 - Math.exp(-FOLLOW_SPEED * delta);
        anchor = anchor.add(target.subtract(anchor).scale(blend));
    }
}
