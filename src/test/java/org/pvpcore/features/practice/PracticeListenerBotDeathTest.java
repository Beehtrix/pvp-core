package org.pvpcore.features.practice;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.pvpcore.features.practice.bot.PracticeBot;
import org.pvpcore.features.practice.bot.PracticeBotBridge;
import org.pvpcore.features.practice.bot.RecordingBody;
import org.pvpcore.features.practice.config.PracticeConfig;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Death-path regression: a Citizens PLAYER NPC dies as a player
 * (PlayerDeathEvent), and its body may already be despawned when the death is
 * handled, so the bot lookup must not depend only on the live entity UUID.
 */
class PracticeListenerBotDeathTest {

    private ServerMock server;
    private Plugin plugin;
    private PracticeManager manager;
    private final List<PracticeBot> removed = new ArrayList<>();
    private final List<PracticeSession> spawned = new ArrayList<>();
    private long corpseDelay;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin();
        PracticeConfig config = PracticeConfig.from(new YamlConfiguration());
        manager = new PracticeManager(plugin, config, null);
        manager.setBridge(new PracticeBotBridge() {
            @Override public boolean isAvailable() { return true; }
            @Override public String unavailableDetail() { return ""; }
            @Override public PracticeBot spawn(PracticeSession session) { spawned.add(session); return null; }
            @Override public void remove(PracticeBot bot) { removed.add(bot); }
            @Override public void setUsingShield(PracticeBot bot, boolean using) { }
            @Override public void nudgeActiveItem(PracticeBot bot) { }
            @Override public void hideBotFrom(PracticeBot bot, Player viewer) { }
            @Override public void showBotTo(PracticeBot bot, Player viewer) { }
            @Override public long corpseDelayTicks(PracticeBot bot) { return corpseDelay; }
        });
        server.getPluginManager().registerEvents(
                new PracticeListener(manager, config, null), plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void playerDeathRespawnsTheBotOnce() {
        PracticeSession session = sessionWithBot(server.addPlayer());
        PracticeBot bot = session.bot();
        Player botEntity = (Player) bot.entity();

        PlayerDeathEvent event = playerDeath(botEntity);
        server.getPluginManager().callEvent(event);
        server.getPluginManager().callEvent(playerDeath(botEntity)); // same-tick burst
        server.getScheduler().performTicks(1);

        assertEquals(List.of(bot), removed);      // bridge removal ran exactly once
        assertEquals(List.of(session), spawned);   // and the respawn task spawned once
        assertTrue(event.getDrops().isEmpty());
        assertEquals(0, event.getDroppedExp());
    }

    @Test
    void playerDeathOfANonBotIsIgnored() {
        Player player = server.addPlayer();
        PlayerDeathEvent event = playerDeath(player);
        server.getPluginManager().callEvent(event);
        server.getScheduler().performTicks(1);

        assertEquals(List.of(), removed);
        assertEquals(List.of(), spawned);
        assertEquals(1, event.getDrops().size());
        assertEquals(30, event.getDroppedExp());
    }

    @Test
    void entityDeathStillRespawnsTheMannequinBot() {
        PracticeSession session = sessionWithBot(server.addPlayer());
        WorldMock world = server.addSimpleWorld("mannequin-death");
        Zombie mannequinLike = world.spawn(new Location(world, 0, 64, 0), Zombie.class);
        PracticeBot bot = new PracticeBot(UUID.randomUUID(),
                new RecordingBody(mannequinLike), null);
        session.setBot(bot);
        manager.registerBot(bot);

        EntityDeathEvent event = new EntityDeathEvent(mannequinLike, damage(),
                new ArrayList<>(List.of(new ItemStack(Material.ROTTEN_FLESH))));
        server.getPluginManager().callEvent(event);
        server.getScheduler().performTicks(1);

        assertEquals(List.of(bot), removed);
        assertEquals(List.of(session), spawned);
        assertTrue(event.getDrops().isEmpty());
    }

    @Test
    void playerDeathResolvesTheBotAfterTheNpcDespawned() {
        PracticeSession session = sessionWithBot(server.addPlayer());
        PracticeBot bot = session.bot();
        Player botEntity = (Player) bot.entity();
        // The damage handler resolves the bot while the entity is still alive...
        assertSame(bot, manager.botByEntityUuid(botEntity.getUniqueId()));
        // ...then Citizens despawns the NPC before the death event is handled.
        ((RecordingBody) bot.body()).entityDespawned = true;

        PlayerDeathEvent event = playerDeath(botEntity);
        server.getPluginManager().callEvent(event);
        server.getScheduler().performTicks(1);

        assertEquals(List.of(bot), removed);
        assertEquals(List.of(session), spawned);
        assertNull(session.bot());
    }

    @Test
    void botDeathSuppressesTheDeathMessage() {
        PracticeSession session = sessionWithBot(server.addPlayer());
        Player botEntity = (Player) session.bot().entity();
        PlayerDeathEvent botDeath = playerDeath(botEntity);
        server.getPluginManager().callEvent(botDeath);
        assertNull(botDeath.getDeathMessage());

        Player player = server.addPlayer();
        PlayerDeathEvent playerDeath = playerDeath(player);
        server.getPluginManager().callEvent(playerDeath);
        assertEquals("slain", playerDeath.getDeathMessage());
    }

    @Test
    void respawnWaitsForCorpseDelayWhenBackendReportsOne() {
        corpseDelay = 15;
        PracticeSession session = sessionWithBot(server.addPlayer());
        PracticeBot bot = session.bot();
        Player botEntity = (Player) bot.entity();

        server.getPluginManager().callEvent(playerDeath(botEntity));
        server.getScheduler().performTicks(1);

        assertEquals(List.of(bot), removed);
        assertEquals(List.of(), spawned);

        server.getScheduler().performTicks(14);
        assertEquals(List.of(session), spawned);
    }

    @Test
    void playerDeathResolverRunsAtLowestPriority() throws NoSuchMethodException {
        org.bukkit.event.EventHandler handler = PracticeListener.class
                .getMethod("onBotPlayerDeath", PlayerDeathEvent.class)
                .getAnnotation(org.bukkit.event.EventHandler.class);
        assertEquals(org.bukkit.event.EventPriority.LOWEST, handler.priority());
    }

    /** Starts a LOCAL session for a fresh owner and attaches a bot over {@code botEntity}. */
    private PracticeSession sessionWithBot(Player botEntity) {
        Player owner = server.addPlayer();
        owner.addAttachment(plugin, "pvpcore.practice.use", true);
        assertTrue(manager.start(owner, PracticeMode.LOCAL));
        PracticeSession session = manager.session(owner.getUniqueId());
        PracticeBot bot = new PracticeBot(UUID.randomUUID(), new RecordingBody(botEntity), null);
        session.setBot(bot);
        manager.registerBot(bot);
        return session;
    }

    private static PlayerDeathEvent playerDeath(Player player) {
        return new PlayerDeathEvent(player, damage(),
                new ArrayList<>(List.of(new ItemStack(Material.DIAMOND_SWORD))), 30, "slain");
    }

    private static DamageSource damage() {
        return DamageSource.builder(DamageType.GENERIC).build();
    }
}
