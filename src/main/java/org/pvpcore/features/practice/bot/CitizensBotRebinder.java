package org.pvpcore.features.practice.bot;

import net.citizensnpcs.api.event.NPCSpawnEvent;
import net.citizensnpcs.api.event.SpawnReason;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.PracticeModule;
import org.pvpcore.features.practice.model.PracticeSession;

/**
 * Re-applies practice-bot state when Citizens recreates a practice NPC's entity
 * mid-session (respawn / chunk load / timed respawn): LoginCore metadata,
 * owner-only visibility and the session kit. Server thread only.
 * Only loaded behind {@link CitizensGate} once Citizens is eligible.
 */
public final class CitizensBotRebinder implements Listener {

    private final PracticeManager manager;

    public CitizensBotRebinder(PracticeManager manager) {
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onNpcSpawn(NPCSpawnEvent event) {
        SpawnReason reason = event.getReason();
        if (reason != SpawnReason.RESPAWN && reason != SpawnReason.CHUNK_LOAD
                && reason != SpawnReason.TIMED_RESPAWN) {
            return;
        }
        if (event.getNPC() == null || manager == null) {
            return;
        }
        Entity entity = event.getNPC().getEntity();
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        PracticeBot bot = manager.botByEntityUuid(living.getUniqueId());
        if (bot == null) {
            return;
        }
        // The new entity has no active item: drop the stale raise belief before re-kitting.
        bot.onBodyRecreated();
        PracticeModule.markPracticeBot(manager.plugin(), living);
        PracticeSession session = manager.sessionOfBot(bot.uuid());
        if (session != null) {
            PracticeBotVisibility.sync(bot);
            if (session.settings() != null) {
                bot.applyKit(session.settings().kitContents());
            }
        }
    }
}
