package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NmsServerPlayerGateTest {

    @Test
    void supportsOnlyVerifiedRange() {
        assertTrue(NmsServerPlayerGate.supportsServer("26.3"));
        assertTrue(NmsServerPlayerGate.supportsServer("26.4"));
        assertFalse(NmsServerPlayerGate.supportsServer("1.21.11"));
        assertFalse(NmsServerPlayerGate.supportsServer("26.2"));
        assertFalse(NmsServerPlayerGate.supportsServer("26.5"));
        assertFalse(NmsServerPlayerGate.supportsServer("unknown"));
        assertFalse(NmsServerPlayerGate.supportsServer(null));
    }

    @Test
    void statusUnderMockBukkitIsIneligibleWithANonBlankDetail() {
        MockBukkit.mock();
        try {
            NmsServerPlayerGate.Status status = NmsServerPlayerGate.status();
            assertFalse(status.eligible());
            assertNotNull(status.unavailableDetail());
            assertFalse(status.unavailableDetail().isBlank());
        } finally {
            MockBukkit.unmock();
        }
    }
}
