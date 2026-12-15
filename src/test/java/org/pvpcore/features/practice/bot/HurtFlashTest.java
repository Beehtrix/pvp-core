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
    void yawUsesFacingConvention() {
        Location bot = new Location(null, 0, 0, 0);
        assertEquals(0f, HurtFlash.yawFrom(bot, new Location(null, 0, 0, 1)), 1e-4);    // south +Z
        assertEquals(90f, HurtFlash.yawFrom(bot, new Location(null, -1, 0, 0)), 1e-4);  // west -X
        assertEquals(-90f, HurtFlash.yawFrom(bot, new Location(null, 1, 0, 0)), 1e-4);  // east +X
        assertEquals(180f, HurtFlash.yawFrom(bot, new Location(null, 0, 0, -1)), 1e-4); // north -Z
    }

    @Test
    void windowIsTenTicksWithNegativeSentinelPassing() {
        assertTrue(HurtFlash.withinWindow(100, 90));
        assertFalse(HurtFlash.withinWindow(100, 95));
        assertTrue(HurtFlash.withinWindow(5, -100));
    }
}
