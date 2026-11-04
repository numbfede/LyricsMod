package dev.numbfede.lyricsmod.core;

/**
 * Sceglie a che distanza dalla camera mettere il testo durante una cinematica.
 * Il testo può passare davanti o dietro al giocatore, ma il suo piano non deve attraversarne il corpo.
 */
public final class CinematicDepth {
    /** Spazio libero attorno al giocatore: corpo, braccia e piano inclinato dal tilt. */
    static final float BODY_MARGIN = 1.5f;

    private CinematicDepth() {
    }

    /** {@code playerDepth}: distanza del giocatore lungo la direzione di vista, negativa se è dietro la camera. */
    public static float target(float baseDistance, float playerDepth) {
        if (playerDepth > baseDistance + BODY_MARGIN) {
            return baseDistance; // Giocatore lontano: il testo gli passa davanti.
        }
        return Math.max(baseDistance, playerDepth + BODY_MARGIN); // Altrimenti resta dietro di lui.
    }
}
