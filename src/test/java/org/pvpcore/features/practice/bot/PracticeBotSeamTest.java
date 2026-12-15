package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.features.practice.gui.BotInventoryMapping;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class PracticeBotSeamTest {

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
    void delegatesIdentityEquipmentHealthAndLookAtToBody() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, player.getLocation());
        assertSame(player, bot.entity());
        assertEquals(player.getEntityId(), bot.entityId());
        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.NETHERITE_SWORD, body.equipment().getItemInMainHand().getType());
        assertEquals(Material.SHIELD, body.equipment().getItemInOffHand().getType());
        Location threat = player.getLocation().add(0, 0, 2);
        bot.face(threat);
        assertEquals(threat, body.lastLookAt);
    }

    @Test void entityIdentityFollowsBodyRecreation() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        assertEquals(player.getEntityId(), bot.entityId());
        assertEquals(player.getUniqueId(), bot.entityUuid());
        Player replacement = server.addPlayer();
        body.rebind(replacement);                       // simulates a Citizens entity recreation
        assertEquals(replacement.getEntityId(), bot.entityId());
        assertEquals(replacement.getUniqueId(), bot.entityUuid());
    }
}
