package org.pvpcore.features.practice;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.features.practice.bot.PracticeBot;
import org.pvpcore.features.practice.bot.RecordingBody;
import org.pvpcore.features.practice.config.PracticeConfig;
import org.pvpcore.features.practice.model.BotSettings;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeListenerShieldStunTest {

    private ServerMock server;
    private PracticeManager manager;
    private PracticeListener listener;
    private Player attacker;
    private PracticeBot bot;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        manager = new PracticeManager(null, null, null);
        PracticeConfig config = PracticeConfig.from(new YamlConfiguration());
        listener = new PracticeListener(manager, config, null);
        Player victim = server.addPlayer();
        attacker = server.addPlayer();
        attacker.getInventory().setItemInMainHand(new ItemStack(Material.IRON_AXE));
        bot = new PracticeBot(UUID.randomUUID(), new RecordingBody(victim), null);
        bot.setSettings(new BotSettings(config));
        manager.registerBot(bot);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void zeroFinalDamageStunsTheShield() {
        listener.onBotDamageOutcome(hit(0.0));
        assertTrue(bot.shieldDisabledUntilTick() > 0);
    }

    @Test
    void nonZeroFinalDamageDoesNotStun() {
        listener.onBotDamageOutcome(hit(8.0));
        assertEquals(0, bot.shieldDisabledUntilTick());
    }

    @Test
    void nonAxeHitsDoNotStun() {
        attacker.getInventory().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        listener.onBotDamageOutcome(hit(0.0));
        assertEquals(0, bot.shieldDisabledUntilTick());
    }

    private EntityDamageByEntityEvent hit(double damage) {
        return new EntityDamageByEntityEvent(attacker, bot.entity(),
                EntityDamageEvent.DamageCause.ENTITY_ATTACK, damage);
    }
}
