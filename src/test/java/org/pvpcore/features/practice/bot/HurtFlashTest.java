package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HurtFlashTest {

    @Test
    void flashesOnlyOnUncancelledPositiveDamage() {
        assertTrue(HurtFlash.shouldFlash(false, 8.0));
        assertFalse(HurtFlash.shouldFlash(false, 0.0));   // fully blocked shield hit
        assertFalse(HurtFlash.shouldFlash(true, 8.0));
    }

    @Test
    void yawIsVanillaRelativeToEntityYaw() {
        Location bot = new Location(null, 0, 0, 0, 0f, 0f);
        assertEquals(90f, HurtFlash.yawFrom(bot, new Location(null, 0, 0, 1)), 1e-4);
        assertEquals(0f, HurtFlash.yawFrom(bot, new Location(null, 1, 0, 0)), 1e-4);
        bot.setYaw(90f);
        assertEquals(0f, HurtFlash.yawFrom(bot, new Location(null, 0, 0, 1)), 1e-4);
    }

    @Test
    void nonFiniteOrNullLocationsYieldZero() {
        Location bot = new Location(null, 0, 0, 0);
        assertEquals(0f, HurtFlash.yawFrom(bot, null));
        assertEquals(0f, HurtFlash.yawFrom(null, bot));
        assertEquals(0f, HurtFlash.yawFrom(bot, new Location(null, Double.NaN, 0, 0)));
    }

    @Test
    void canFlashMeansTheWindowHasElapsed() {
        assertTrue(HurtFlash.canFlash(100, 90));
        assertFalse(HurtFlash.canFlash(100, 95));
        assertTrue(HurtFlash.canFlash(5, -100));
    }
}
