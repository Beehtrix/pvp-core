package org.pvpcore.features.practice;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeModuleMetadataTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void metadataKeyMatchesLoginCoreContract() {
        assertEquals("pvpcore_practice_bot", PracticeModule.BOT_METADATA);
    }

    @Test
    void markerSetsMetadataOnEntity() {
        Player player = server.addPlayer();
        Plugin plugin = MockBukkit.createMockPlugin();
        PracticeModule.markPracticeBot(plugin, player);
        assertTrue(player.hasMetadata(PracticeModule.BOT_METADATA));
    }
}
