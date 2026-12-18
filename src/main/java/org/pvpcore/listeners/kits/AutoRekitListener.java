/*
 * Copyright 2022-2026 Noah Ross
 *
 * This file is part of Kits.
 *
 * Kits is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Affero General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Kits is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Affero General Public License for
 * more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with Kits. If not, see <https://www.gnu.org/licenses/>.
 */
package org.pvpcore.listeners.kits;

import org.pvpcore.features.kits.KitManager;
import org.pvpcore.features.kits.KitsContext;
import org.pvpcore.features.kits.PublicKitState;
import org.pvpcore.util.kits.LocationAccess;
import org.pvpcore.util.kits.LocationFeature;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import java.util.Map;
import java.util.UUID;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Set;

public class AutoRekitListener implements Listener {
    private final Plugin plugin;
    private final KitsContext kits;
    private final Map<UUID, BukkitTask> pendingRespawns = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<String> warnedMissingKits = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** One token per player's pending rekit continuation; a newer attempt supersedes an older one. */
    private final Map<UUID, Integer> rekitAttempts = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger attemptCounter =
            new java.util.concurrent.atomic.AtomicInteger();

    private enum KitOutcome {
        APPLIED, DEFERRED, MISSING, FAILED
    }

    public AutoRekitListener(Plugin plugin, KitsContext kits) {
        this.plugin = plugin;
        this.kits = kits;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        org.pvpcore.config.kits.KitsSettings settings = kits == null ? null : kits.settings();
        if (settings == null || !kits.isEnabled()) return;
        if (!settings.bool("rekit.respawn.enabled", false)) return;
        Player player = event.getPlayer();
        if (!player.hasPermission("perplayerkit.rekitonrespawn")) return;
        long delay = Math.max(1, settings.longValue("rekit.respawn.delay-ticks", 0));
        // Check the actual destination after respawning, including later teleports during the delay.
        cancelRespawn(player);
        BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pendingRespawns.remove(player.getUniqueId());
            if (plugin.getServer().getPlayer(player.getUniqueId()) == player)
                restore(player, "rekit.respawn", "perplayerkit.rekitonrespawn", LocationFeature.REKIT_RESPAWN);
        }, delay);
        pendingRespawns.put(player.getUniqueId(), task);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { cancelRespawn(event.getPlayer()); }

    private void cancelRespawn(Player player) {
        BukkitTask task = pendingRespawns.remove(player.getUniqueId());
        if (task != null) task.cancel();
        rekitAttempts.remove(player.getUniqueId());
    }

    /** Cancels all pending rekit respawns when the kits module tears down. */
    public void shutdown() {
        for (BukkitTask task : pendingRespawns.values()) task.cancel();
        pendingRespawns.clear();
        warnedMissingKits.clear();
        rekitAttempts.clear();
    }

    @EventHandler
    public void onPlayerKill(PlayerDeathEvent event) {
        org.pvpcore.config.kits.KitsSettings settings = kits == null ? null : kits.settings();
        if (settings == null || !kits.isEnabled()) return;
        if (!settings.bool("rekit.kill.enabled", false)) return;
        Player killer = event.getEntity().getKiller();
        if (killer != null) restore(killer, "rekit.kill", "perplayerkit.rekitonkill", LocationFeature.REKIT_KILL);
    }

    private void restore(Player player, String path, String permission, LocationFeature feature) {
        org.pvpcore.config.kits.KitsSettings settings = kits == null ? null : kits.settings();
        if (settings == null) return;
        KitManager km = kits.kitManager();
        LocationAccess locationAccess = kits.locationAccess();
        if (!player.isOnline() || player.isDead() || !player.hasPermission(permission)
                || km == null || km.isLoading(player.getUniqueId())
                || (locationAccess != null && !locationAccess.check(player, feature).allowed())) return;
        org.pvpcore.config.kits.KitsSettings.RekitMappings mappings = path.equals("rekit.respawn")
                ? settings.rekitRespawn() : settings.rekitKill();
        List<String> regions = List.of();
        if (mappings.hasRegionEntries(player.getWorld().getName())) {
            if (locationAccess == null) return;
            try { regions = locationAccess.regions(player); }
            catch (LocationAccess.RegionUnavailableException e) {
                locationAccess.warn(path + ".kits", player, e);
                return;
            }
        }
        String configured = mappings.resolve(player.getWorld().getName(), regions);
        KitOutcome outcome = configured == null
                ? KitOutcome.MISSING
                : giveConfiguredPublicKit(player, km, configured, path);
        if (outcome == KitOutcome.MISSING) {
            KitManager.KitReference ref = km.getLastKitReference(player.getUniqueId());
            if (ref != null && player.hasPermission(ref.publicId() == null ? "perplayerkit.kit" : "perplayerkit.publickit"))
                km.loadLastKit(player);
        }
        // A deferred kit restores the ender chest when it applies; failed kits must not touch
        // the inventory at all.
        if ((outcome == KitOutcome.APPLIED || outcome == KitOutcome.MISSING)
                && settings.bool(path + ".restore-enderchest", false)
                && player.hasPermission("perplayerkit.enderchest")) km.restoreLastEnderchest(player);
    }

    private KitOutcome giveConfiguredPublicKit(Player player, KitManager km, String configured, String path) {
        if (km == null || !player.hasPermission("perplayerkit.publickit")) return KitOutcome.MISSING;
        String id = km.getPublicKitList().stream().map(kit -> kit.id)
                .filter(key -> key.equalsIgnoreCase(configured)).findFirst().orElse(configured);
        switch (km.publicKitState(id)) {
            case LOADED:
                return km.loadPublicKitSilent(player, id) ? KitOutcome.APPLIED : KitOutcome.FAILED;
            case UNLOADED:
            case LOADING:
                deferRekit(player, km, id, path);
                return KitOutcome.DEFERRED;
            case FAILED:
                warnOnce(path + ":failed:" + id, path + " could not load public kit '" + configured
                        + "'; keeping the player's inventory.");
                return KitOutcome.FAILED;
            case MISSING:
            default:
                warnOnce(path + ":missing:" + configured, path
                        + " is configured to give public kit '" + configured + "' but that kit has no saved contents. "
                        + "Using the player's last loaded kit instead.");
                return KitOutcome.MISSING;
        }
    }

    /**
     * One-shot continuation on the public-kit load future. It re-checks the player and the
     * selection instead of polling, and expires after a bounded wait.
     */
    private void deferRekit(Player player, KitManager km, String id, String path) {
        org.pvpcore.config.kits.KitsSettings settings = kits == null ? null : kits.settings();
        UUID uuid = player.getUniqueId();
        int attempt = attemptCounter.incrementAndGet();
        rekitAttempts.put(uuid, attempt);
        KitManager.KitReference expected = km.getLastKitReference(uuid);
        // For UNLOADED this also starts the load we are waiting on.
        km.loadPublicKitFromDB(id).whenComplete((unused, error) ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (!Integer.valueOf(attempt).equals(rekitAttempts.remove(uuid))) {
                        return; // superseded by a newer attempt or expired
                    }
                    Player current = plugin.getServer().getPlayer(uuid);
                    if (current == null || current.isDead()) return;
                    if (km.getLastKitReference(uuid) != expected) {
                        return; // a newer manual selection wins over the delayed rekit
                    }
                    if (km.publicKitState(id) != PublicKitState.LOADED) {
                        warnOnce(path + ":failed:" + id, path + " could not load public kit '" + id
                                + "'; keeping the player's inventory.");
                        return;
                    }
                    km.loadPublicKitSilent(current, id);
                    if (settings != null && settings.bool(path + ".restore-enderchest", false)
                            && current.hasPermission("perplayerkit.enderchest")) {
                        km.restoreLastEnderchest(current);
                    }
                }));
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> rekitAttempts.remove(uuid, attempt), 100L);
    }

    private void warnOnce(String key, String message) {
        if (warnedMissingKits.add(key)) plugin.getLogger().warning(message);
    }
}
