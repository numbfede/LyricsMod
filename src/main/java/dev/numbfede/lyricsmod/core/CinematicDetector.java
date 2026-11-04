package dev.numbfede.lyricsmod.core;

/**
 * Riconosce una camera cinematica dal suo effetto, senza dipendere dal codice di altre mod:
 * il giocatore è fermo ma la camera guarda altrove, è molto lontana oppure è passata a un'altra entità.
 * Va bene per AFK Cinematics e per mod simili.
 */
public final class CinematicDetector {
    private static final float ANGLE_TOLERANCE_DEG = 8f;
    private static final float STILL_TOLERANCE_DEG = 0.01f;
    private static final double MAX_NORMAL_DISTANCE = 6.0;
    private static final long ENTER_DELAY_MS = 600;
    private static final long EXIT_DELAY_MS = 250;

    private float previousPlayerYaw = Float.NaN;
    private float previousPlayerPitch = Float.NaN;
    private boolean active;
    private long signalSince = -1;
    private long clearSince = -1;

    /** Da chiamare a ogni frame. Restituisce lo stato aggiornato. */
    public boolean update(float cameraYaw, float cameraPitch, float playerYaw, float playerPitch,
                          double cameraDistance, boolean cameraIsPlayer, long nowMs) {
        boolean playerStill = !Float.isNaN(previousPlayerYaw)
                && Math.abs(angleDifference(playerYaw, previousPlayerYaw)) < STILL_TOLERANCE_DEG
                && Math.abs(playerPitch - previousPlayerPitch) < STILL_TOLERANCE_DEG;
        previousPlayerYaw = playerYaw;
        previousPlayerPitch = playerPitch;

        boolean signal = !cameraIsPlayer
                || cameraDistance > MAX_NORMAL_DISTANCE
                || (playerStill && !followsPlayer(cameraYaw, cameraPitch, playerYaw, playerPitch));

        if (signal) {
            clearSince = -1;
            if (signalSince < 0) {
                signalSince = nowMs;
            }
            if (nowMs - signalSince >= ENTER_DELAY_MS) {
                active = true;
            }
        } else {
            signalSince = -1;
            if (clearSince < 0) {
                clearSince = nowMs;
            }
            if (nowMs - clearSince >= EXIT_DELAY_MS) {
                active = false;
            }
        }
        return active;
    }

    public boolean isActive() {
        return active;
    }

    /** Vero per prima persona e terza persona, comprese la visuale frontale specchiata. */
    private static boolean followsPlayer(float cameraYaw, float cameraPitch, float playerYaw, float playerPitch) {
        boolean behind = Math.abs(angleDifference(cameraYaw, playerYaw)) < ANGLE_TOLERANCE_DEG
                && Math.abs(cameraPitch - playerPitch) < ANGLE_TOLERANCE_DEG;
        boolean front = Math.abs(angleDifference(cameraYaw, playerYaw + 180f)) < ANGLE_TOLERANCE_DEG
                && Math.abs(cameraPitch + playerPitch) < ANGLE_TOLERANCE_DEG;
        return behind || front;
    }

    private static float angleDifference(float a, float b) {
        float difference = (a - b) % 360f;
        if (difference > 180f) {
            difference -= 360f;
        } else if (difference < -180f) {
            difference += 360f;
        }
        return difference;
    }
}
