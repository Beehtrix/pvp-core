package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RespawnBreakerTest {

    @Test void fifthDeathInsideTheWindowBacksOff() {
        RespawnBreaker b = new RespawnBreaker();
        for (int i = 0; i < 4; i++) assertEquals(0, b.recordDeath(0));
        assertEquals(RespawnBreaker.BACKOFF_TICKS, b.recordDeath(0));
    }

    @Test void windowExpiryResetsTheStreak() {
        RespawnBreaker b = new RespawnBreaker();
        for (int i = 0; i < 4; i++) b.recordDeath(0);
        assertEquals(0, b.recordDeath(RespawnBreaker.WINDOW_TICKS + 1));
    }

    @Test void laterDeathsKeepBackingOffAndResetClears() {
        RespawnBreaker b = new RespawnBreaker();
        for (int i = 0; i < 5; i++) b.recordDeath(0);
        assertEquals(RespawnBreaker.BACKOFF_TICKS, b.recordDeath(50));
        b.reset();
        assertEquals(0, b.recordDeath(60));
    }
}
