package org.pvpcore.features.practice.bot;

import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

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

    @Test
    void statusReportsAbsentPresentDisabledAndEnabled() {
        ServerMock server = MockBukkit.mock();
        try {
            assertFalse(CitizensGate.status().present());
            // createMockPlugin loads (and enables) the plugin into the plugin manager.
            Plugin citizens = MockBukkit.createMockPlugin("Citizens");
            assertTrue(CitizensGate.status().present());
            server.getPluginManager().disablePlugin(citizens);
            assertFalse(CitizensGate.status().enabled());
            server.getPluginManager().enablePlugin(citizens);
            assertTrue(CitizensGate.status().enabled());
        } finally {
            MockBukkit.unmock();
        }
    }
}
