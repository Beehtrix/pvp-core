package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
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
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), player.getEntityId(),
                player.getUniqueId(), body, player.getLocation());
        assertSame(player, bot.entity());
        assertEquals(player.getEntityId(), bot.entityId());
        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.NETHERITE_SWORD, body.equipment().getItemInMainHand().getType());
        assertEquals(Material.SHIELD, body.equipment().getItemInOffHand().getType());
        Location threat = player.getLocation().add(0, 0, 2);
        bot.face(threat);
        assertEquals(threat, body.lastLookAt);
    }

    /** Test body delegating to a mock player; visibility/use/remove are no-ops under MockBukkit. */
    static final class RecordingBody implements PracticeBotBody {
        private final Player player;
        Location lastLookAt;

        RecordingBody(Player player) {
            this.player = player;
        }

        @Override public LivingEntity entity() { return player; }
        @Override public int entityId() { return player.getEntityId(); }
        @Override public UUID entityUuid() { return player.getUniqueId(); }
        @Override public Location location() { return player.getLocation(); }
        @Override public boolean isValid() { return player.isValid(); }
        @Override public EntityEquipment equipment() { return player.getEquipment(); }
        @Override public double health() { return player.getHealth(); }
        @Override public void setHealth(double health) { player.setHealth(health); }
        @Override public double maxHealth() { return player.getMaxHealth(); }
        @Override public AttributeInstance attribute(Attribute attribute) { return player.getAttribute(attribute); }
        @Override public void setRotation(float yaw, float pitch) { player.setRotation(yaw, pitch); }
        @Override public void setHeadYaw(float yaw) { player.setRotation(yaw, player.getLocation().getPitch()); }
        @Override public void lookAt(Location target) { lastLookAt = target; }
        @Override public void startUsing(EquipmentSlot slot) { }
        @Override public void stopUsing() { }
        @Override public void hideFrom(Player viewer) { }
        @Override public void showTo(Player viewer) { }
        @Override public void remove() { }
    }
}
