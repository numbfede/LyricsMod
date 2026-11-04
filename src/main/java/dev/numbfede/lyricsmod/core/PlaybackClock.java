package dev.numbfede.lyricsmod.core;

/**
 * Stima la posizione tra un aggiornamento e l'altro del player, che può essere raro.
 * Se il player non espone la posizione, conta dal momento in cui ha rilevato il brano.
 */
public final class PlaybackClock {
    private static final long MAX_SAMPLE_AGE_MS = 3_600_000;
    /** Sotto questa differenza si tiene la stima: su macOS ogni lettura ha qualche decina di ms di ritardo. */
    private static final long JITTER_TOLERANCE_MS = 250;

    private long basePositionMs;
    private long baseTimeMs;
    private boolean playing;
    private boolean started;
    private long lastSamplePositionMs = Long.MIN_VALUE;
    private long lastSampleUpdatedMs = Long.MIN_VALUE;

    public synchronized void update(long positionMs, long durationMs, long updatedAtMs, boolean nowPlaying, long nowMs) {
        boolean hasTimeline = durationMs > 0 || positionMs > 0;

        if (!hasTimeline) {
            if (!started) {
                basePositionMs = 0;
                baseTimeMs = nowMs;
            } else if (playing != nowPlaying) {
                basePositionMs = positionAt(nowMs);
                baseTimeMs = nowMs;
            }
        } else {
            boolean newSample = positionMs != lastSamplePositionMs || updatedAtMs != lastSampleUpdatedMs;
            boolean withinJitter = started && playing && nowPlaying && updatedAtMs > 0
                    && Math.abs(positionAt(updatedAtMs) - positionMs) < JITTER_TOLERANCE_MS;
            if (newSample && withinJitter) {
                lastSamplePositionMs = positionMs;
                lastSampleUpdatedMs = updatedAtMs;
            } else if (newSample) {
                boolean credible = updatedAtMs > 0 && updatedAtMs <= nowMs && nowMs - updatedAtMs < MAX_SAMPLE_AGE_MS;
                basePositionMs = positionMs;
                baseTimeMs = credible ? updatedAtMs : nowMs;
                lastSamplePositionMs = positionMs;
                lastSampleUpdatedMs = updatedAtMs;
            } else if (playing != nowPlaying) {
                // Pausa o ripresa senza un nuovo campione: si continua dalla posizione stimata.
                basePositionMs = positionAt(nowMs);
                baseTimeMs = nowMs;
            }
        }

        started = true;
        playing = nowPlaying;
    }

    public synchronized long positionAt(long nowMs) {
        long elapsed = playing ? Math.max(0, nowMs - baseTimeMs) : 0;
        return Math.max(0, basePositionMs + elapsed);
    }
}
