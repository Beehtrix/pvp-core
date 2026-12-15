package org.pvpcore.features.practice;

import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.Plugin;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.config.Messages;
import org.pvpcore.features.practice.bot.BotBackend;
import org.pvpcore.features.practice.bot.BotBackendSelector;
import org.pvpcore.features.practice.bot.BotPingPacketListener;
import org.pvpcore.features.practice.bot.CitizensBotBridge;
import org.pvpcore.features.practice.bot.CitizensBotRebinder;
import org.pvpcore.features.practice.bot.CitizensGate;
import org.pvpcore.features.practice.bot.HurtFlashRelay;
import org.pvpcore.features.practice.bot.LazyBotBridge;
import org.pvpcore.features.practice.bot.MannequinBotBridge;
import org.pvpcore.features.practice.bot.PracticeBotBridge;
import org.pvpcore.util.VersionSupport;
import org.pvpcore.features.practice.config.PracticeConfig;
import org.pvpcore.features.practice.world.PocketDimensionManager;
import org.pvpcore.mechanic.PacketEventsGate;
import org.pvpcore.module.PvPCoreModule;

import java.io.File;
import java.util.Set;

/** Practice bot feature: sessions, void arena, native mannequin bot and its GUIs. */
public final class PracticeModule implements PvPCoreModule {

    /**
     * Metadata key LoginCore checks to exempt practice bots from pre-auth
     * restrictions (its {@code PreAuthRestrictionListener.isPracticeBot}).
     * Must stay {@code "pvpcore_practice_bot"}.
     */
    public static final String BOT_METADATA = "pvpcore_practice_bot";

    /** Marks a bot entity for the LoginCore auth exemption; no-op on nulls. Public: bridges live in the bot subpackage. */
    public static void markPracticeBot(Plugin plugin, Entity entity) {
        if (plugin != null && entity != null) {
            entity.setMetadata(BOT_METADATA, new FixedMetadataValue(plugin, true));
        }
    }

    private final PvPCorePlugin plugin;
    private PracticeConfig config;
    private PracticeMessages messages;
    private PracticeCommand command;
    private PocketDimensionManager dimension;
    private PracticeManager manager;
    private PracticeBotBridge bridge;
    private PracticeListener listener;
    private org.bukkit.scheduler.BukkitTask botTickTask;
    private Object pingListener;
    private Object citizensRebinder;

    public PracticeModule(PvPCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "practice";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("kits", "combat");
    }

    @Override
    public void enable(PvPCorePlugin plugin) {
        config = PracticeConfig.load(plugin);
        messages = new PracticeMessages(Messages.load(plugin,
                new File(plugin.getDataFolder(), "messages.yml"), "messages.yml", "pvpcore"));
        command = new PracticeCommand(this);
        PluginCommand bukkit = plugin.getCommand("practice");
        if (bukkit == null) {
            plugin.getLogger().warning("practice: command 'practice' is missing from plugin.yml.");
        } else {
            bukkit.setExecutor(command);
            bukkit.setTabCompleter(command);
        }
        if (config.enabled()) {
            dimension = new PocketDimensionManager(plugin, config);
            // Bukkit forbids createWorld() during startup; runTask defers to the next tick.
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (dimension != null) {
                    dimension.initializeWorld();
                }
            });
            manager = new PracticeManager(plugin, config, dimension);
            // Resolve on first use, not here: pvp-core loads at STARTUP while Citizens
            // enables at POSTWORLD, so an enable-time gate would freeze AUTO on Mannequin.
            PracticeManager lazyManager = manager;
            bridge = new LazyBotBridge(() -> createBridge(lazyManager));
            manager.setBridge(bridge);
            // One tick later PacketEvents (also post-STARTUP) is enabled; the relay
            // class is only touched inside this gated, linkage-guarded block.
            plugin.getServer().getScheduler().runTask(plugin, this::wireHurtFlashRelay);
            listener = new PracticeListener(manager, config, dimension);
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
            botTickTask = plugin.getServer().getScheduler().runTaskTimer(plugin,
                    () -> manager.tickBots(), 1L, 1L);
            var combatManager = plugin.combat() == null ? null
                    : plugin.combat().getCombatManager();
            if (combatManager != null) {
                combatManager.setTagVeto((a, b) -> manager.isBotEntity(a) || manager.isBotEntity(b));
            }
            // pvp-core may enable before PacketEvents; deferring to the next tick
            // (after the enable phase) lets the late-loading probe succeed.
            if (plugin.getServer().getPluginManager().getPlugin("PacketEvents") != null) {
                plugin.getServer().getScheduler().runTask(plugin, this::tryStartPingListener);
            }
        }
        plugin.getLogger().info("practice: " + (available() ? "enabled" : "disabled in config") + ".");
    }

    /**
     * Picks the bot backend behind the Citizens gate: {@link CitizensGate} and
     * {@link BotBackendSelector} run first (no Citizens types), and only the
     * CITIZENS branch loads {@link CitizensBotBridge}. One log line names the
     * chosen backend and the decision reason. Called lazily by {@link LazyBotBridge}
     * on first use, after every plugin (Citizens included) has enabled.
     */
    PracticeBotBridge createBridge(PracticeManager manager) {
        CitizensGate.Status status = CitizensGate.status();
        BotBackendSelector.Decision decision = BotBackendSelector.decide(
                config.defaultBotBackend(), VersionSupport.minecraftVersion(),
                status.present(), status.enabled());
        if (decision.backend() == BotBackend.CITIZENS) {
            try {
                PracticeBotBridge citizens = new CitizensBotBridge(manager);
                registerCitizensRebinder(manager);
                plugin.getLogger().info("practice: bot backend Citizens (Citizens "
                        + (status.version() == null ? "unknown" : status.version())
                        + "; " + decision.reason() + ")");
                return citizens;
            } catch (LinkageError | RuntimeException failure) {
                plugin.getLogger().warning("practice: bot backend Mannequin ("
                        + decision.reason() + "; Citizens bridge failed: "
                        + failure.getMessage() + ")");
                return new MannequinBotBridge(manager);
            }
        }
        plugin.getLogger().info("practice: bot backend Mannequin (" + decision.reason() + ")");
        return new MannequinBotBridge(manager);
    }

    /**
     * Registers the Citizens entity-recreation rebinder once (CITIZENS branch only,
     * so no Citizens class loads on the Mannequin path). Failure logs and continues
     * with the Citizens bridge; {@link #disable()} unregisters it.
     */
    private void registerCitizensRebinder(PracticeManager manager) {
        if (citizensRebinder != null) {
            return;
        }
        try {
            CitizensBotRebinder rebinder = new CitizensBotRebinder(manager);
            plugin.getServer().getPluginManager().registerEvents(rebinder, plugin);
            citizensRebinder = rebinder;
        } catch (LinkageError | RuntimeException failure) {
            citizensRebinder = null;
            plugin.getLogger().warning("practice: Citizens rebind listener registration failed: "
                    + failure.getMessage());
        }
    }

    /** Wires the hurt-flash relay once, gated on PacketEvents; logs once when disabled. */
    private void wireHurtFlashRelay() {
        if (manager == null) {
            return;
        }
        if (!PacketEventsGate.ready()) {
            plugin.getLogger().warning("practice: hurt-flash relay disabled ("
                    + PacketEventsGate.unavailableDetail() + ")");
            return;
        }
        try {
            manager.setHurtFlashSink(HurtFlashRelay.create(manager));
        } catch (LinkageError | RuntimeException failure) {
            plugin.getLogger().warning("practice: hurt-flash relay disabled ("
                    + PacketEventsGate.unavailableDetail() + "; " + failure.getMessage() + ")");
        }
    }

    /**
     * Starts the ping listener if PacketEvents is enabled by now. No-op when
     * already started, when this instance was disabled (stale scheduled task),
     * or when PacketEvents is absent/not yet enabled.
     */
    boolean tryStartPingListener() {
        if (pingListener != null || manager == null || config == null || !config.enabled()) {
            return false;
        }
        if (!plugin.getServer().getPluginManager().isPluginEnabled("PacketEvents")) {
            return false;
        }
        try {
            pingListener = BotPingPacketListener.start(manager);
            manager.setSessionEndHook(ownerId -> {
                if (pingListener instanceof BotPingPacketListener ping) {
                    ping.clearOwner(ownerId);
                }
            });
            return true;
        } catch (Throwable failure) {
            plugin.getLogger().warning("practice: packet-delay listener unavailable: "
                    + failure.getMessage());
            return false;
        }
    }

    @Override
    public void disable() {
        runDisableStep("ping-listener", () -> {
            Object local = pingListener; pingListener = null;
            if (local != null) BotPingPacketListener.stop(local);
        });
        runDisableStep("bot-tick-task", () -> {
            var local = botTickTask; botTickTask = null;
            if (local != null) local.cancel();
        });
        runDisableStep("end-all", () -> {
            PracticeManager local = manager; manager = null;
            if (local != null) local.endAll(EndReason.DISABLE);
        });
        runDisableStep("bridge", () -> bridge = null);
        runDisableStep("listener", () -> {
            var local = listener; listener = null;
            if (local != null) HandlerList.unregisterAll(local);
        });
        runDisableStep("citizens-rebind-listener", () -> {
            Object local = citizensRebinder; citizensRebinder = null;
            if (local instanceof org.bukkit.event.Listener rebinder) HandlerList.unregisterAll(rebinder);
        });
        runDisableStep("dimension", () -> {
            PocketDimensionManager local = dimension; dimension = null;
            if (local != null) local.shutdown();
        });
        runDisableStep("combat-veto", () -> {
            var combatManager = plugin.combat() == null ? null : plugin.combat().getCombatManager();
            if (combatManager != null) {
                combatManager.setTagVeto(null);
            }
        });
    }

    private void runDisableStep(String name, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException failure) {
            if (plugin != null) {
                plugin.getLogger().warning("practice: disable step '" + name + "' failed: " + failure);
            }
        }
    }

    @Override
    public void reload() {
        if (manager != null) {
            manager.endAll(EndReason.RELOAD);
        }
        disable();
        enable(plugin);
    }

    /** True when the feature is enabled in config. */
    public boolean available() {
        return config != null && config.enabled();
    }

    public PracticeConfig config() {
        return config;
    }

    public PracticeMessages messages() {
        return messages;
    }

    public PvPCorePlugin plugin() {
        return plugin;
    }

    public PracticeManager manager() {
        return manager;
    }

    public PocketDimensionManager dimension() {
        return dimension;
    }

    void handle(Player player, PracticeSubcommand sub) {
        if (messages == null) {
            return;
        }
        if (!available() || manager == null) {
            messages.unavailable(player, "disabled in practice/config.yml");
            return;
        }
        switch (sub) {
            case LOCAL -> {
                if (!config.localSpawnEnabled()) {
                    messages.unavailable(player, "local spawn disabled in practice/config.yml");
                    return;
                }
                manager.start(player, PracticeMode.LOCAL);
            }
            case VOID -> manager.start(player, PracticeMode.VOID);
            case RESET -> manager.resetArena(player);
            case LEAVE -> manager.leave(player);
            case OPEN -> {
                if (manager.session(player.getUniqueId()) != null) {
                    manager.openGui(player);
                } else if (config.voidDefaultEnabled()) {
                    manager.start(player, PracticeMode.VOID);
                } else if (!config.localSpawnEnabled()) {
                    messages.unavailable(player, "local spawn disabled in practice/config.yml");
                } else {
                    manager.start(player, PracticeMode.LOCAL);
                }
            }
        }
    }
}
