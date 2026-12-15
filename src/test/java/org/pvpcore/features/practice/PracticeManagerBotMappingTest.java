package org.pvpcore.features.practice;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.features.practice.bot.MannequinBotBridge;
import org.pvpcore.features.practice.bot.PracticeBot;
import org.pvpcore.features.practice.bot.PracticeBotBridge;
import org.pvpcore.features.practice.bot.RecordingBody;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeManagerBotMappingTest {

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
    void entityUuidMappingFollowsRegisterAndUnregister() {
        PracticeManager manager = new PracticeManager(null, null, null);
        UUID owner = UUID.randomUUID();
        Player p1 = server.addPlayer(), p2 = server.addPlayer();
        UUID e1 = p1.getUniqueId(), e2 = p2.getUniqueId();
        PracticeBot a = new PracticeBot(PracticeBot.uuidFor(owner, 0), new RecordingBody(p1), null);
        PracticeBot b = new PracticeBot(PracticeBot.uuidFor(owner, 0), new RecordingBody(p2), null);
        manager.registerBot(a);
        assertSame(a, manager.botByEntityUuid(e1));
        assertTrue(manager.isBotEntity(e1));
        manager.unregisterBot(a);
        assertNull(manager.botByEntityUuid(e1)); // no stale mapping after death/respawn removal
        manager.registerBot(b);
        assertNull(manager.botByEntityUuid(e1));
        assertSame(b, manager.botByEntityUuid(e2));
    }

    @Test void entityUuidMappingFollowsBodyRecreation() {
        PracticeManager manager = new PracticeManager(null, null, null);
        Player old = server.addPlayer(), replacement = server.addPlayer();
        RecordingBody body = new RecordingBody(old);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        manager.registerBot(bot);
        UUID oldUuid = old.getUniqueId();
        body.rebind(replacement);
        assertSame(bot, manager.botByEntityUuid(replacement.getUniqueId()));
        assertNull(manager.botByEntityUuid(oldUuid));
    }

    @Test
    void bridgeAvailableWithoutPacketEventsOrNms() {
        assertTrue(new MannequinBotBridge(null).isAvailable());
    }

    @Test
    void flashHurtWithoutASinkReturnsFalse() {
        PracticeManager manager = new PracticeManager(null, null, null);
        assertFalse(manager.flashHurt(new PracticeBot(UUID.randomUUID(), null, null), 0f));
    }

    @Test
    void bridgeIsInjectedAsTheSeamType() {
        PracticeManager manager = new PracticeManager(null, null, null);
        PracticeBotBridge fake = new PracticeBotBridge() {
            @Override public boolean isAvailable() { return false; }
            @Override public String unavailableDetail() { return "fake"; }
            @Override public PracticeBot spawn(PracticeSession session) { return null; }
            @Override public void remove(PracticeBot bot) { }
            @Override public void setUsingShield(PracticeBot bot, boolean using) { }
            @Override public void nudgeActiveItem(PracticeBot bot) { }
            @Override public void hideBotFrom(PracticeBot bot, Player viewer) { }
            @Override public void showBotTo(PracticeBot bot, Player viewer) { }
        };
        manager.setBridge(fake);
        assertSame(fake, manager.bridge());
    }

    @Test void respawnBotUnknownIdIsNoop() {
        PracticeManager manager = new PracticeManager(null, null, null);
        manager.respawnBot(UUID.randomUUID()); // must not throw
    }

    @Test
    void oneFailingBotTickIsIsolatedAndCounted() {
        PracticeManager manager = new PracticeManager(null, null, null);
        RecordingBody first = new RecordingBody(server.addPlayer());
        RecordingBody second = new RecordingBody(server.addPlayer());
        first.throwOnTickBody = true;
        second.throwOnTickBody = true;
        PracticeBot firstBot = new PracticeBot(UUID.randomUUID(), first, null);
        PracticeBot secondBot = new PracticeBot(UUID.randomUUID(), second, null);
        manager.registerBot(firstBot);
        manager.registerBot(secondBot);

        // Both throw, yet both are attempted: a failure never skips the rest of the pass.
        assertDoesNotThrow(manager::tickBots);
        assertEquals(1, first.tickBodyCalls);
        assertEquals(1, second.tickBodyCalls);
        assertEquals(1, firstBot.tickFailures());
        assertEquals(1, secondBot.tickFailures());

        assertDoesNotThrow(manager::tickBots);
        assertEquals(2, firstBot.tickFailures());
        assertEquals(2, secondBot.tickFailures());
    }
}
