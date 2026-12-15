package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.pvpcore.features.practice.config.PracticeConfig;
import org.pvpcore.features.practice.gui.BotInventoryMapping;
import org.pvpcore.features.practice.model.BotSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test void blockingIsReadFromTheBodyAtTheBlockDelayBoundary() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        body.activeItemIsShield = true;
        body.activeItemUsedTicks = PracticeBot.SHIELD_BLOCK_DELAY_TICKS - 1;
        assertFalse(bot.isBlockingTracked());
        body.activeItemUsedTicks = PracticeBot.SHIELD_BLOCK_DELAY_TICKS;
        assertTrue(bot.isBlockingTracked());
        body.activeItemIsShield = false;
        assertFalse(bot.isBlockingTracked());
    }

    @Test void shieldHandPrefersOffhandThenMainhand() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        assertNull(bot.shieldHand());
        player.getEquipment().setItemInMainHand(new ItemStack(Material.SHIELD));
        assertEquals(EquipmentSlot.HAND, bot.shieldHand());
        player.getEquipment().setItemInOffHand(new ItemStack(Material.SHIELD));
        assertEquals(EquipmentSlot.OFF_HAND, bot.shieldHand());
    }

    @Test void healthIsDelegatedToTheBody() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        bot.body().setHealth(5.0);
        assertEquals(5.0, bot.body().health(), 1e-9);
        assertEquals(5.0, player.getHealth(), 1e-9);
    }

    @Test
    void shieldHandMainhandPutsTheShieldInTheMainHand() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        settings.setShieldHand(org.pvpcore.features.practice.model.BotHand.MAINHAND);
        bot.setSettings(settings);
        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.SHIELD, body.equipment().getItemInMainHand().getType());
    }

    @Test
    void starterKitProactivelyEquipsMainhandTotemFromReserve() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        settings.setTotemHand(org.pvpcore.features.practice.model.BotHand.MAINHAND);
        bot.setSettings(settings);
        List<Boolean> uses = new java.util.ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.TOTEM_OF_UNDYING, body.equipment().getItemInMainHand().getType());
        assertEquals(Material.SHIELD, body.equipment().getItemInOffHand().getType());
        // starter reserve totem stack (kit slot 9 -> reserve 8, amount 2) decremented to 1
        assertEquals(1, bot.reserve()[8].getAmount());
        bot.tick();
        assertEquals(java.util.List.of(true), uses); // shield still raises offhand
    }

    @Test
    void doubleTotemEquipsBothHandsAndNeverRaisesTheShield() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        settings.setDoubleTotem(true);
        bot.setSettings(settings);
        List<Boolean> uses = new java.util.ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.TOTEM_OF_UNDYING, body.equipment().getItemInMainHand().getType());
        assertEquals(Material.TOTEM_OF_UNDYING, body.equipment().getItemInOffHand().getType());
        bot.tick();
        server.getScheduler().performTicks(10);
        bot.tick();
        assertEquals(java.util.List.of(), uses);
        assertFalse(bot.isBlockingTracked());
    }

    @Test
    void reserveEmptyKeepsAuthoredHandItems() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        settings.setTotemHand(org.pvpcore.features.practice.model.BotHand.MAINHAND);
        bot.setSettings(settings);
        ItemStack[] kit = new ItemStack[41];
        kit[0] = new ItemStack(Material.NETHERITE_SWORD);
        kit[40] = new ItemStack(Material.SHIELD);
        bot.applyKit(kit);
        assertEquals(Material.NETHERITE_SWORD, body.equipment().getItemInMainHand().getType());
        assertEquals(Material.SHIELD, body.equipment().getItemInOffHand().getType());
    }

    private PracticeBotBridge recordingBridge(List<Boolean> uses) {
        return new PracticeBotBridge() {
            @Override public boolean isAvailable() { return true; }
            @Override public String unavailableDetail() { return ""; }
            @Override public PracticeBot spawn(org.pvpcore.features.practice.model.PracticeSession session) { return null; }
            @Override public void remove(PracticeBot b) { }
            // Both real bridges start/stop use on the resolved hand; model that here.
            @Override public void setUsingShield(PracticeBot b, boolean using) {
                uses.add(using);
                if (b == null || b.body() == null) {
                    return;
                }
                if (using) {
                    EquipmentSlot hand = b.shieldHand();
                    if (hand != null) {
                        b.body().startUsing(hand);
                    }
                } else {
                    b.body().stopUsing();
                }
            }
            // nudge models the pinned bridge contract: it ensures the shield is active.
            @Override public void nudgeActiveItem(PracticeBot b) { if (b != null) { b.ensureShieldActive(); } }
            @Override public void hideBotFrom(PracticeBot b, Player viewer) { }
            @Override public void showBotTo(PracticeBot b, Player viewer) { }
        };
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

    @Test void externallyClearedShieldIsRestartedOnTheNextTick() {
        Player player = server.addPlayer();
        player.getEquipment().setItemInOffHand(new ItemStack(Material.SHIELD));
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        bot.setSettings(new BotSettings(PracticeConfig.from(new YamlConfiguration())));
        List<Boolean> uses = new ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        bot.tick();
        assertEquals(List.of(true), uses);
        assertEquals(EquipmentSlot.OFF_HAND, body.lastUsed);
        assertTrue(body.activeItemIsShield);
        body.activeItemIsShield = false;                 // totem pop / expiry / external clear
        body.activeItemUsedTicks = 0;
        bot.tick();
        assertEquals(List.of(true, true), uses);         // restarted instead of staying lowered
        assertTrue(body.activeItemIsShield);
        assertEquals(0, body.activeItemUsedTicks);       // the block delay restarts with the use
    }

    @Test void alreadyActiveShieldKeepsItsBlockProgress() {
        Player player = server.addPlayer();
        player.getEquipment().setItemInOffHand(new ItemStack(Material.SHIELD));
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        bot.setSettings(new BotSettings(PracticeConfig.from(new YamlConfiguration())));
        List<Boolean> uses = new ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        bot.tick();
        body.activeItemUsedTicks = PracticeBot.SHIELD_BLOCK_DELAY_TICKS - 1;
        bot.tick();
        assertEquals(List.of(true), uses);              // no restart while the shield is active
        assertEquals(PracticeBot.SHIELD_BLOCK_DELAY_TICKS - 1, body.activeItemUsedTicks);
    }

    @Test void bodyRecreationReRaisesTheShield() {
        Player player = server.addPlayer();
        player.getEquipment().setItemInOffHand(new ItemStack(Material.SHIELD));
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        bot.setSettings(new BotSettings(PracticeConfig.from(new YamlConfiguration())));
        List<Boolean> uses = new ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        bot.tick();
        assertEquals(List.of(true), uses);
        body.activeItemUsedTicks = PracticeBot.SHIELD_BLOCK_DELAY_TICKS;
        assertTrue(bot.isBlockingTracked());
        Player replacement = server.addPlayer();
        replacement.getEquipment().setItemInOffHand(new ItemStack(Material.SHIELD));
        body.rebind(replacement);                       // the same-bot recreation the rebinder handles
        bot.onBodyRecreated();
        assertFalse(bot.isBlockingTracked());           // the recreated entity carries no active item
        bot.tick();
        assertEquals(List.of(true, true), uses);        // re-raised instead of suppressed by stale state
        assertTrue(body.activeItemIsShield);
        assertEquals(0, body.activeItemUsedTicks);
    }

    @Test
    void tickBodyRunsOncePerBotTick() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        bot.tick();
        assertEquals(1, body.tickBodyCalls);
        bot.tick();
        assertEquals(2, body.tickBodyCalls);
    }

    @Test
    void dyingBodyIsNotTickedMutatedOrBridged() {
        Player player = server.addPlayer();
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        List<Boolean> uses = new ArrayList<>();
        bot.setBridge(recordingBridge(uses));
        body.dying = true;

        assertDoesNotThrow(bot::tick);
        assertEquals(0, body.tickBodyCalls);
        assertTrue(uses.isEmpty());
        // Identity stays readable for death-event lookup while the corpse exists.
        assertEquals(player.getUniqueId(), bot.entityUuid());

        bot.applyKit(BotInventoryMapping.starterKit());
        assertEquals(Material.AIR, body.equipment().getItemInMainHand().getType());
    }

    @Test void knockbackToggleDrivesTheResistanceAttributeLive() {
        PlayerMock player = server.addPlayer();
        player.registerAttribute(Attribute.KNOCKBACK_RESISTANCE);
        RecordingBody body = new RecordingBody(player);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
        BotSettings settings = new BotSettings(PracticeConfig.from(new YamlConfiguration()));
        bot.setSettings(settings);
        settings.setKnockbackEnabled(false);
        bot.tick();
        assertEquals(1.0, player.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getBaseValue(), 1e-9);
        settings.setKnockbackEnabled(true);
        bot.tick();
        assertEquals(0.0, player.getAttribute(Attribute.KNOCKBACK_RESISTANCE).getBaseValue(), 1e-9);
    }
}
