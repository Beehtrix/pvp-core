package org.pvpcore.features.practice;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.pvpcore.features.practice.bot.MannequinBotBridge;
import org.pvpcore.features.practice.bot.PracticeBot;
import org.pvpcore.features.practice.bot.PracticeBotBridge;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeManagerBotMappingTest {

    @Test
    void entityUuidMappingFollowsRegisterAndUnregister() {
        PracticeManager manager = new PracticeManager(null, null, null);
        UUID owner = UUID.randomUUID();
        UUID e1 = UUID.randomUUID(), e2 = UUID.randomUUID();
        PracticeBot a = new PracticeBot(PracticeBot.uuidFor(owner, 0), 1, e1, null, null);
        PracticeBot b = new PracticeBot(PracticeBot.uuidFor(owner, 0), 2, e2, null, null);
        manager.registerBot(a);
        assertSame(a, manager.botByEntityUuid(e1));
        assertTrue(manager.isBotEntity(e1));
        manager.unregisterBot(a);
        assertNull(manager.botByEntityUuid(e1)); // no stale mapping after death/respawn removal
        manager.registerBot(b);
        assertNull(manager.botByEntityUuid(e1));
        assertSame(b, manager.botByEntityUuid(e2));
    }

    @Test
    void bridgeAvailableWithoutPacketEventsOrNms() {
        assertTrue(new MannequinBotBridge(null).isAvailable());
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
}
