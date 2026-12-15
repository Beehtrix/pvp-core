package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeBotTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test void spawnImmunityIsStrictlyBeforeTheBoundary() {
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), null, null);
        bot.markSpawned(100);
        assertTrue(bot.isSpawnImmune(119));
        assertFalse(bot.isSpawnImmune(120));
    }

    @Test void unmarkedBotIsNeverSpawnImmune() {
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), null, null);
        assertFalse(bot.isSpawnImmune(0));
    }

    @Test void finishRespawnReleasesTheGuardOnTheOldBot() {
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), null, null);
        assertTrue(bot.beginRespawn());
        assertFalse(bot.beginRespawn());
        bot.finishRespawn();
        assertTrue(bot.beginRespawn());
    }
}
