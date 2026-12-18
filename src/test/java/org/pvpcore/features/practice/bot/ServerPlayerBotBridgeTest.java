package org.pvpcore.features.practice.bot;

import org.bukkit.GameMode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.UUID;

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

    @Test
    void corpseRegistryTracksByUuidAndCompletesValueScoped() {
        ServerPlayerBotBridge.CorpseRegistry registry = new ServerPlayerBotBridge.CorpseRegistry();
        UUID botId = UUID.randomUUID();
        Runnable first = () -> { };
        Runnable second = () -> { };

        assertFalse(registry.isPending(botId));
        assertTrue(registry.add(botId, first));
        assertFalse(registry.add(botId, second), "first teardown wins");
        assertTrue(registry.isPending(botId));

        registry.complete(botId, second);        // a stale task cannot evict the live entry
        assertTrue(registry.isPending(botId));
        registry.complete(botId, first);
        assertFalse(registry.isPending(botId));

        assertTrue(registry.add(botId, second));
        assertEquals(List.of(second), registry.drainAll());
        assertFalse(registry.isPending(botId));
    }
}
