package org.pvpcore.features.practice.bot;

/**
 * Bounded respawn breaker: consecutive bot deaths inside one window back off.
 * Pure tick arithmetic, server thread only (called from {@code respawnBot}).
 */
public final class RespawnBreaker {

    public static final int MAX_CONSECUTIVE_DEATHS = 5;
    public static final long WINDOW_TICKS = 100;
    public static final long BACKOFF_TICKS = 100;

    private int deaths;
    private long windowStart;

    /** Records one death; returns the respawn delay (0, or BACKOFF_TICKS from the 5th death inside the window). */
    public long recordDeath(long nowTick) {
        if (deaths == 0 || nowTick - windowStart > WINDOW_TICKS) {
            deaths = 0;
            windowStart = nowTick;
        }
        deaths++;
        return deaths >= MAX_CONSECUTIVE_DEATHS ? BACKOFF_TICKS : 0;
    }

    public void reset() {
        deaths = 0;
        windowStart = 0;
    }
}
