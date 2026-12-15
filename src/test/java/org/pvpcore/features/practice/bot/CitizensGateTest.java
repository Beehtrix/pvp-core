package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitizensGateTest {

    @Test
    void supportsOnlyVerifiedRange() {
        assertTrue(CitizensGate.supportsServer("26.3"));
        assertTrue(CitizensGate.supportsServer("26.4"));
        assertFalse(CitizensGate.supportsServer("1.21.11"));
        assertFalse(CitizensGate.supportsServer("26.2"));
        assertFalse(CitizensGate.supportsServer("unknown"));
    }
}
