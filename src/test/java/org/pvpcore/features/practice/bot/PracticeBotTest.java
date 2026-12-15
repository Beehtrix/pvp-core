package org.pvpcore.features.practice.bot;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.features.practice.config.PracticeConfig;
import org.pvpcore.features.practice.model.BotSettings;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeBotTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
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

    @Test void regenTickForwardsTheNaturalRegenSetting() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        bot.setSettings(settings);
        settings.setNaturalRegen(false);
        bot.tick();
        assertEquals(Boolean.FALSE, body.lastRegenPin);
        settings.setNaturalRegen(true);
        bot.tick();
        assertEquals(Boolean.TRUE, body.lastRegenPin);
    }
}
