package org.pvpcore.features.kits;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.kits.KitsSettingsTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitLoadPolicyTest {

    @Test
    void defaultsAreFiveSecondsAndDropOverflow() {
        KitLoadPolicy policy = KitLoadPolicy.from(KitsSettingsTestSupport.empty());
        assertEquals(5, policy.cooldownSeconds());
        assertTrue(policy.overflowDrop());
    }

    @Test
    void destroyOverflowAndZeroCooldownParse() {
        KitLoadPolicy policy = KitLoadPolicy.from(KitsSettingsTestSupport.of("""
                kits:
                  load-cooldown-seconds: 0
                  load-overflow: destroy
                """));
        assertEquals(0, policy.cooldownSeconds());
        assertFalse(policy.overflowDrop());
    }

    @Test
    void negativeCooldownClampsToZero() {
        KitLoadPolicy policy = KitLoadPolicy.from(KitsSettingsTestSupport.of("""
                kits:
                  load-cooldown-seconds: -30
                """));
        assertEquals(0, policy.cooldownSeconds());
    }

    @Test
    void missingSettingsUseTheOldDefaults() {
        KitLoadPolicy policy = KitLoadPolicy.from(null);
        assertEquals(5, policy.cooldownSeconds());
        assertTrue(policy.overflowDrop());
    }
}
