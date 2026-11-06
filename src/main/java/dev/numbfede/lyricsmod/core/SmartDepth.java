package dev.numbfede.lyricsmod.core;

/**
 * Posizionamento intelligente: se tra la camera e una parola c'è un blocco o un'entità,
 * la parola viene avvicinata lungo la stessa linea di vista. Rimpicciolendola nella stessa
 * proporzione resta identica a schermo, ma non sparisce più dentro ai muri.
 */
public final class SmartDepth {
    /** Spazio lasciato davanti all'ostacolo, in blocchi. */
    public static final float MARGIN = 0.35f;
    /** Più vicino di così il testo diventerebbe troppo piccolo da leggere bene. */
    public static final float MIN_DISTANCE = 0.6f;
    private static final float SPEED_IN = 14f;
    private static final float SPEED_OUT = 4f;

    private SmartDepth() {
    }

    /**
     * Fattore da applicare alla distanza della parola: 1 se la vista è libera.
     * {@code hitDistance} è la distanza del primo ostacolo, o un valore negativo se non ce ne sono.
     */
    public static float factor(float hitDistance, float wordDistance) {
        if (!(wordDistance > 0) || hitDistance < 0 || hitDistance >= wordDistance) {
            return 1f;
        }
        float wanted = Math.max(MIN_DISTANCE, hitDistance - MARGIN);
        return Math.max(0.01f, Math.min(1f, wanted / wordDistance));
    }

    /**
     * Avvicina {@code current} a {@code target}: verso la camera rapidamente, così la parola non
     * attraversa il muro, e indietro con calma, così non rimbalza a ogni passo.
     */
    public static float approach(float current, float target, float deltaSeconds) {
        if (!Float.isFinite(current)) {
            return target;
        }
        float speed = target < current ? SPEED_IN : SPEED_OUT;
        float blend = (float) (1 - Math.exp(-speed * Math.max(0f, deltaSeconds)));
        return current + (target - current) * blend;
    }
}
