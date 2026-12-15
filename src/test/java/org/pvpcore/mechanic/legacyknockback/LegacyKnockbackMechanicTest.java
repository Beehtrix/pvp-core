package org.pvpcore.mechanic.legacyknockback;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The dampener to undo is the summed attribute, not the highest enchantment level. */
class LegacyKnockbackMechanicTest {

    @Test
    void recoversTheOriginalFromTheRealAttributeValue() {
        // Two Blast Protection III pieces: 6 * 0.15 = 0.9 resistance, so the
        // event carries 10% of the original knockback.
        assertEquals(1.0, LegacyKnockbackMechanic.legacyMagnitude(0.1, 0.9, 3), 1.0E-9);
        // Four Blast Protection IV pieces clamp to 1.0: unrecoverable.
        assertTrue(Double.isNaN(LegacyKnockbackMechanic.legacyMagnitude(0.0, 1.0, 4)));
    }

    @Test
    void keepsThe1_19_3IntegerRoundingBug() {
        // (int)(1.0 * 3 * 0.15) == 0: the legacy formula subtracts nothing.
        assertEquals(1.0, LegacyKnockbackMechanic.legacyMagnitude(1.0, 0.0, 3), 1.0E-9);
        // Large knockback does lose whole points: (int)(10 * 4 * 0.15) == 6.
        assertEquals(4.0, LegacyKnockbackMechanic.legacyMagnitude(10.0, 0.0, 4), 1.0E-9);
    }

    @Test
    void noResistanceIsAPureIdentity() {
        assertEquals(0.4, LegacyKnockbackMechanic.legacyMagnitude(0.4, 0.0, 4), 1.0E-9);
    }
}
