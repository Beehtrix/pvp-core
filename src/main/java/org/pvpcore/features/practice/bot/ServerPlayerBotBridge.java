package org.pvpcore.features.practice.bot;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.PracticeModule;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bridge for the internal ServerPlayer bot. It owns the spawn sequence, the
 * owner-only player-info exchange, visibility and the alive-path removal; the
 * body owns the per-tick player advance and the corpse-aware teardown callback
 * installed here before the body escapes.
 *
 * <p>Server thread only. All NMS handles stay {@code Object} and go through
 * {@link ServerPlayerAccess}.</p>
 */
public final class ServerPlayerBotBridge implements PracticeBotBridge {

    private final PracticeManager manager;
    private final ServerPlayerAccess access;
    // Corpse window: a dead bot is unregistered at once, its entity removed after the delay.
    private final CorpseRegistry corpses = new CorpseRegistry();

    public ServerPlayerBotBridge(PracticeManager manager, ServerPlayerAccess access) {
        this.manager = manager;
        this.access = access;
    }

    @Override
    public boolean isAvailable() {
        return access != null && ServerPlayerAccess.resolveAvailability().handled();
    }

    @Override
    public String unavailableDetail() {
        if (access == null) {
            return "ServerPlayerAccess is not provided";
        }
        return ServerPlayerAccess.resolveAvailability().unavailableDetail();
    }

    @Override
    public PracticeBot spawn(PracticeSession session) {
        if (manager == null || session == null || access == null) {
            return null;
        }
        PracticeBot existing = session.bot();
        if (existing != null) {
            if (existing.body() != null && existing.body().isValid()) {
                return existing;
            }
            remove(existing);                    // stale entity: never leak the old body
            session.setBot(null);
        }
        Location anchor = session.arenaCenter() != null ? session.arenaCenter() : session.returnLocation();
        if (anchor == null || anchor.getWorld() == null) {
            return null;
        }
        Plugin plugin = manager.plugin();
        if (plugin == null) {
            return null;
        }
        World world = anchor.getWorld();
        UUID uuid = PracticeBot.uuidFor(session.ownerId(), session.gridSlot());
        String name = PracticeBot.displayName(manager.config() == null ? null : manager.config().botName());
        if (corpses.isPending(uuid)) {
            // The summon caller turns null into its "unavailable/bot spawn failed" message.
            warn(session.ownerId(), "summon refused: the previous bot corpse is still inside its death window");
            return null;
        }

        Chunk chunk = null;
        boolean ticketPinned = false;
        boolean entityAdded = false;
        boolean registered = false;
        Object serverLevel = null;
        Object serverPlayer = null;
        SilentConnection connection = null;
        PracticeBot bot = null;
        boolean playerInfoSent = false;
        try {
            // 4. Chunk pin: force-loaded, then a plugin ticket for the body's lifetime.
            // The flag is set before the call so a throw after the ticket landed still rolls it back.
            chunk = anchor.getChunk();
            chunk.load(true);
            ticketPinned = true;
            chunk.addPluginChunkTicket(plugin);

            // 5-6. Identity, client info and the ServerPlayer itself.
            serverLevel = access.serverLevelHandle(world);
            Object minecraftServer = access.minecraftServerHandle(serverLevel);
            Object profile = access.newGameProfile(uuid, name);
            Object clientInformation = access.defaultClientInformation();
            serverPlayer = access.newServerPlayer(minecraftServer, serverLevel, profile, clientInformation);

            // 7-8. Inert connection pair, listener (assigns player.connection), client-loaded fields.
            connection = new SilentConnection(access);
            Object cookie = access.createInitialCookie(profile);
            SilentGameListener listener =
                    new SilentGameListener(access, minecraftServer, connection, serverPlayer, cookie);
            access.markClientLoaded(listener.handle());
            access.applySkinFlags(serverPlayer);

            // 9-10. Canonical Bukkit entity first, marked for LoginCore, pinned to SURVIVAL,
            // then positioned. getBukkitEntity() caches Paper's single wrapper on the handle
            // before the entity enters the level; a second wrapper would never receive
            // Paper's health syncs (and events carry the canonical one).
            Object craftServer = Bukkit.getServer();
            if (!(access.bukkitEntity(serverPlayer) instanceof Player craftPlayer)) {
                throw new IllegalStateException("canonical Bukkit wrapper is null or not a Player");
            }
            PracticeModule.markPracticeBot(plugin, craftPlayer);
            // Before addFreshEntity/register: a creative-default server would make the bot
            // invulnerable, so the damageable game mode is pinned before any damage window.
            pinSurvival(craftPlayer, plugin);
            access.setPosition(serverPlayer,
                    anchor.getX(), anchor.getY(), anchor.getZ(), anchor.getYaw(), anchor.getPitch());

            // Player info BEFORE addFreshEntity: a real client drops a Player
            // AddEntity that arrives before usable info (Task-16 live: info-after
            // left the bot absent client-side; info-before renders it).
            playerInfoSent = true;
            sendPlayerInfoAdd(session, serverPlayer);

            // 11-12. Enter the level behind the view-distance guard, then leave the player paths.
            // The flag is set before the call: if the add inserts the entity and then throws,
            // the rollback must still attempt the entity removal.
            entityAdded = true;
            access.addFreshEntityGuarded(serverLevel, serverPlayer);
            access.removeFromLevelPlayerLists(serverPlayer);
            assertNotInServerPlayerList(craftServer, serverPlayer);

            // 13. Bot wiring; the removal callback is installed before the body escapes.
            final Object levelHandle = serverLevel;
            final Object playerHandle = serverPlayer;
            ServerPlayerBotBody body =
                    new ServerPlayerBotBody(craftPlayer, connection, listener, access, plugin, chunk);
            bot = new PracticeBot(uuid, body, anchor);
            final PracticeBot createdBot = bot;
            final ServerPlayerBotBody createdBody = body;
            body.setRemovalAction(() -> removeEntity(createdBot, levelHandle, playerHandle,
                    createdBody.isDying()));
            bot.markSpawned(Bukkit.getCurrentTick());
            bot.setBridge(this);
            bot.setSettings(session.settings());
            bot.setOwnerId(session.ownerId());
            bot.setPlugin(plugin);
            manager.registerBot(bot);
            registered = true;
            session.setBot(bot);

            // 14-15. Visibility, then the kit. (Player info was sent before the add.)
            PracticeBotVisibility.sync(bot);
            if (session.settings() != null) {
                bot.applyKit(session.settings().kitContents());
            }
            return bot;
        } catch (Throwable failure) {
            if (playerInfoSent) {
                removePlayerInfoFor(session.ownerId(), uuid);
            }
            rollbackSpawn(session, bot, registered, ticketPinned, chunk, plugin, entityAdded,
                    serverLevel, serverPlayer, connection);
            if (failure instanceof Error error && !(failure instanceof LinkageError)) {
                throw error;    // rolled back first, then preserved: never swallowed
            }
            boolean linkage = failure instanceof LinkageError;
            warn(session.ownerId(), "bot spawn wiring failed: " + failure
                    + (linkage ? "; falling back to Mannequin for this spawn" : ""));
            return linkage ? spawnMannequinFallback(session) : null;
        }
    }

    /** Best-effort spawn rollback in the pinned order; each step is guarded so it never masks the original failure. */
    private void rollbackSpawn(PracticeSession session, PracticeBot bot, boolean registered,
            boolean ticketPinned, Chunk chunk, Plugin plugin, boolean entityAdded,
            Object serverLevel, Object serverPlayer, SilentConnection connection) {
        if (registered) {
            try {
                manager.unregisterBot(bot);
            } catch (RuntimeException ignored) {
                // best-effort rollback
            }
        }
        if (ticketPinned) {
            try {
                chunk.removePluginChunkTicket(plugin);
            } catch (RuntimeException ignored) {
                // best-effort rollback
            }
        }
        if (entityAdded) {
            // The add may have thrown before or after insertion, so both removals are
            // attempted. ServerLevel.removePlayerImmediately is safe on a never-added
            // entity (null level callback); the chunk-source removal can throw in
            // DistanceManager for an untracked player, hence the guard here only.
            try {
                access.removePlayerImmediately(serverLevel, serverPlayer,
                        access.discardedRemovalReason());
            } catch (RuntimeException ignored) {
                // best-effort rollback
            }
            try {
                access.removeEntityFromChunkSource(serverLevel, serverPlayer);
            } catch (RuntimeException ignored) {
                // best-effort rollback
            }
        }
        if (connection != null) {
            connection.closeSilently();
        }
        session.setBot(null);
    }

    /**
     * An old build can miss a member at spawn ({@code NoSuchMethodError}/
     * {@code NoClassDefFoundError}). Fail closed to the always-available
     * Mannequin body for this spawn instead of letting the error escape into
     * the tick task or the summon command.
     */
    private PracticeBot spawnMannequinFallback(PracticeSession session) {
        try {
            return new MannequinBotBridge(manager).spawn(session);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    /**
     * Pins the bot to SURVIVAL so it stays damageable on creative-default
     * servers (creative players are invulnerable). Logs, but does not fail the
     * spawn, when the game mode does not stick.
     *
     * @return true when the player reports SURVIVAL afterwards
     */
    static boolean pinSurvival(Player player, Plugin plugin) {
        if (player == null) {
            return false;
        }
        player.setGameMode(GameMode.SURVIVAL);
        if (player.getGameMode() == GameMode.SURVIVAL) {
            return true;
        }
        if (plugin != null) {
            plugin.getLogger().warning("practice: could not pin the bot to SURVIVAL; it may be invulnerable");
        }
        return false;
    }

    /** Runs from the body's removal path; the body then closes the transport and releases the ticket. */
    private void removeEntity(PracticeBot bot, Object serverLevel, Object serverPlayer, boolean killed) {
        try {
            access.removePlayerImmediately(serverLevel, serverPlayer,
                    killed ? access.killedRemovalReason() : access.discardedRemovalReason());
        } catch (RuntimeException failure) {
            warn(bot.ownerId(), "bot entity removal failed: " + failure);
        }
        try {
            access.removeEntityFromChunkSource(serverLevel, serverPlayer);
        } catch (RuntimeException failure) {
            warn(bot.ownerId(), "bot chunk-source removal failed: " + failure);
        }
        removePlayerInfo(bot);
    }

    @Override
    public void remove(PracticeBot bot) {
        if (bot == null) {
            return;
        }
        if (bot.body() instanceof ServerPlayerBotBody body && body.isDying()) {
            scheduleCorpseRemoval(bot, body);
            return;
        }
        try {
            if (bot.body() != null) {
                bot.body().remove();
            }
        } finally {
            if (manager != null) {
                manager.unregisterBot(bot);
            }
        }
    }

    /**
     * Death path: the bot stops being live immediately (unregistered, no more
     * ticks), while the corpse entity stays for the death animation and is then
     * torn down. The pending task is registered so {@link #shutdown()} can
     * flush it if the module disables inside the window.
     */
    private void scheduleCorpseRemoval(PracticeBot bot, ServerPlayerBotBody body) {
        CorpseTeardown removal = new CorpseTeardown(bot.uuid(), bot, body);
        if (!corpses.add(bot.uuid(), removal)) {
            // A teardown for this deterministic UUID is already pending and its
            // schedule already unregistered the bot. A second live bot with the
            // same UUID cannot exist: spawn refuses while the corpse is pending.
            return;
        }
        if (manager != null) {
            manager.unregisterBot(bot);
        }
        Plugin plugin = manager == null ? null : manager.plugin();
        if (plugin == null) {
            removal.run();
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, removal, Math.max(1L, corpseDelayTicks(bot)));
    }

    /** Flushes any corpse still inside its death window; called on module disable before sessions end. */
    @Override
    public void shutdown() {
        for (Runnable pending : corpses.drainAll()) {
            try {
                pending.run();
            } catch (RuntimeException failure) {
                warn(null, "pending bot corpse removal failed during shutdown: " + failure);
            }
        }
    }

    /** One scheduled corpse teardown; completes itself value-scoped so a stale task cannot evict a newer entry. */
    private final class CorpseTeardown implements Runnable {
        private final UUID botId;
        private final PracticeBot bot;
        private final ServerPlayerBotBody body;

        private CorpseTeardown(UUID botId, PracticeBot bot, ServerPlayerBotBody body) {
            this.botId = botId;
            this.bot = bot;
            this.body = body;
        }

        @Override
        public void run() {
            corpses.complete(botId, this);
            try {
                body.remove();
            } catch (RuntimeException failure) {
                warn(bot.ownerId(), "bot corpse removal failed: " + failure);
            }
        }
    }

    /**
     * Tracks scheduled corpse teardowns by the deterministic bot UUID: a spawn
     * is refused while one is pending, and only the exact registered task can
     * complete an entry.
     */
    static final class CorpseRegistry {
        private final Map<UUID, Runnable> pending = new ConcurrentHashMap<>();

        boolean isPending(UUID botId) {
            return botId != null && pending.containsKey(botId);
        }

        /** Registers a teardown; false when one is already pending (first wins). */
        boolean add(UUID botId, Runnable removal) {
            return botId != null && removal != null && pending.putIfAbsent(botId, removal) == null;
        }

        /** Value-scoped completion: a stale task can never evict a newer entry. */
        void complete(UUID botId, Runnable removal) {
            if (botId != null && removal != null) {
                pending.remove(botId, removal);
            }
        }

        List<Runnable> drainAll() {
            List<Runnable> all = List.copyOf(pending.values());
            pending.clear();
            return all;
        }
    }

    @Override
    public void setUsingShield(PracticeBot bot, boolean using) {
        if (bot == null || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        if (using) {
            EquipmentSlot slot = bot.shieldHand();
            if (slot == null) {
                return;
            }
            bot.body().startUsing(slot);
        } else {
            bot.body().stopUsing();
        }
    }

    /** Ensures the shield is active: starts use on the shield hand if the active item is not a shield. */
    @Override
    public void nudgeActiveItem(PracticeBot bot) {
        if (bot != null) {
            bot.ensureShieldActive();
        }
    }

    @Override
    public void hideBotFrom(PracticeBot bot, Player viewer) {
        PracticeBotVisibility.hideBotFrom(bot, viewer);
    }

    @Override
    public void showBotTo(PracticeBot bot, Player viewer) {
        PracticeBotVisibility.showBotTo(bot, viewer);
    }

    /** The death animation window before the corpse entity is removed. */
    @Override
    public long corpseDelayTicks(PracticeBot bot) {
        return 15;
    }

    private void sendPlayerInfoAdd(PracticeSession session, Object serverPlayer) {
        Player owner = session.ownerId() == null ? null : Bukkit.getPlayer(session.ownerId());
        if (owner == null) {
            return;
        }
        if (!access.hasPlayerInfoHandles()) {
            warn(session.ownerId(), "player-info handles are unavailable; the bot renders with default skin info");
            return;
        }
        try {
            access.sendToPlayer(owner, access.newPlayerInfoAddPacket(serverPlayer));
        } catch (RuntimeException failure) {
            warn(session.ownerId(), "player-info add failed: " + failure);
        }
    }

    private void removePlayerInfo(PracticeBot bot) {
        removePlayerInfoFor(bot.ownerId(), bot.uuid());
    }

    private void removePlayerInfoFor(UUID ownerId, UUID botUuid) {
        Player owner = ownerId == null ? null : Bukkit.getPlayer(ownerId);
        if (owner == null || !access.hasPlayerInfoHandles()) {
            return;
        }
        try {
            access.sendToPlayer(owner, access.newPlayerInfoRemovePacket(botUuid));
        } catch (RuntimeException failure) {
            warn(ownerId, "player-info remove failed: " + failure);
        }
    }

    /** The bot must never be in the NMS player list; warn only, never mutate it here. */
    private void assertNotInServerPlayerList(Object craftServer, Object serverPlayer) {
        try {
            List<?> players = access.serverPlayerList(craftServer);
            if (players.contains(serverPlayer)) {
                warn(null, "bot was found in the server player list after spawn; investigate the spawn path");
            }
        } catch (RuntimeException failure) {
            warn(null, "could not read the server player list for the bot hygiene assert: " + failure);
        }
    }

    private void warn(UUID ownerId, String message) {
        Plugin plugin = manager == null ? null : manager.plugin();
        if (plugin != null) {
            plugin.getLogger().warning("practice: " + message
                    + (ownerId == null ? "" : " for owner " + ownerId));
        }
    }
}
