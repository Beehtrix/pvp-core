package org.pvpcore.features.practice.bot;

import org.bukkit.GameMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPlayerBotBridgeTest {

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
    void pinsTheBotToSurvivalSoItStaysDamageable() {
        PlayerMock player = server.addPlayer();
        player.setGameMode(GameMode.CREATIVE);

        assertTrue(ServerPlayerBotBridge.pinSurvival(player, null));
        assertEquals(GameMode.SURVIVAL, player.getGameMode());
    }

    @Test
    void nullPlayerIsIgnored() {
        assertFalse(ServerPlayerBotBridge.pinSurvival(null, null));
    }
}
