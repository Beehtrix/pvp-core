package org.pvpcore.features.practice.bot;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.event.SpawnReason;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.PracticeModule;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.UUID;

/**
 * Bridge primitives for the Citizens bot, used by {@link PracticeBot}.
 * Server thread only. Only loaded behind {@link CitizensGate} once Citizens
 * is eligible; a new NPC is created per spawn (respawn removes + respawns).
 */
public final class CitizensBotBridge implements PracticeBotBridge {

    private final PracticeManager manager;

    public CitizensBotBridge(PracticeManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean isAvailable() {
        return CitizensAPI.hasImplementation();
    }

    @Override
    public String unavailableDetail() {
        return "Citizens API implementation is not available";
    }

    @Override
    public PracticeBot spawn(PracticeSession session) {
        if (manager == null || session == null) {
            return null;
        }
        if (session.bot() != null) {
            return session.bot();
        }
        Location anchor = session.arenaCenter() != null ? session.arenaCenter() : session.returnLocation();
        if (anchor == null || anchor.getWorld() == null) {
            return null;
        }
        UUID uuid = PracticeBot.uuidFor(session.ownerId(), session.gridSlot());
        String name = truncate(manager.config() == null ? null : manager.config().botName(), 16);
        NPC npc = null;
        PracticeBot bot = null;
        try {
            npc = CitizensAPI.getNPCRegistry().createNPC(EntityType.PLAYER, name);
            if (npc == null) {
                return null;
            }
            npc.data().set(NPC.Metadata.REMOVE_FROM_PLAYERLIST, true);
            npc.data().set(NPC.Metadata.REMOVE_FROM_TABLIST, true);
            npc.data().set(NPC.Metadata.SHOULD_SAVE, false);
            npc.setProtected(false);
            if (!npc.spawn(anchor, SpawnReason.PLUGIN)) {
                destroyQuietly(npc);
                warn(session, "Citizens NPC spawn returned false; no bot body");
                return null;
            }
            Entity spawned = npc.getEntity();
            if (!(spawned instanceof LivingEntity living)) {
                destroyQuietly(npc);
                return null;
            }
            bot = new PracticeBot(uuid, living.getEntityId(), living.getUniqueId(),
                    new CitizensBotBody(npc, living, manager.plugin()), anchor);
            bot.setBridge(this);
            bot.setSettings(session.settings());
            bot.setOwnerId(session.ownerId());
            bot.setPlugin(manager.plugin());
            // Before registerBot: the first damage event must already see the LoginCore exemption.
            PracticeModule.markPracticeBot(manager.plugin(), living);
            // Registry before setBot: listeners can recognise the bot from the first event.
            manager.registerBot(bot);
            session.setBot(bot);
            syncVisibility(bot, session.ownerId());
            if (session.settings() != null) {
                bot.applyKit(session.settings().kitContents());
            }
        } catch (Exception | LinkageError failure) {
            destroyQuietly(npc);
            if (bot != null) {
                manager.unregisterBot(bot);
            }
            session.setBot(null);
            boolean linkage = failure instanceof LinkageError;
            warn(session, "bot spawn wiring failed: " + failure
                    + (linkage ? "; falling back to Mannequin for this spawn" : ""));
            return linkage ? spawnMannequinFallback(session) : null;
        }
        return bot;
    }

    /**
     * An old Citizens build that still enables can miss an API method at spawn
     * ({@code NoSuchMethodError}/{@code NoClassDefFoundError}). Fail closed to
     * the always-available Mannequin body for this spawn instead of letting the
     * error escape into the tick task or the summon command.
     */
    private PracticeBot spawnMannequinFallback(PracticeSession session) {
        try {
            return new MannequinBotBridge(manager).spawn(session);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private void warn(PracticeSession session, String message) {
        if (manager.plugin() != null) {
            manager.plugin().getLogger().warning("practice: " + message
                    + " for owner " + session.ownerId());
        }
    }

    @Override
    public void remove(PracticeBot bot) {
        if (bot == null) {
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

    @Override
    public void setUsingShield(PracticeBot bot, boolean using) {
        if (bot == null || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        if (using) {
            var equipment = bot.body().equipment();
            boolean offhandShield = equipment != null
                    && equipment.getItemInOffHand() != null
                    && equipment.getItemInOffHand().getType() == Material.SHIELD;
            bot.body().startUsing(offhandShield ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND);
        } else {
            bot.body().stopUsing();
        }
    }

    /** No-op: a real ServerPlayer runs the vanilla use-item tick. */
    @Override
    public void nudgeActiveItem(PracticeBot bot) {
    }

    /** Shows the bot to its owner and hides it from every other online player. */
    private void syncVisibility(PracticeBot bot, UUID ownerId) {
        if (bot == null || bot.body() == null) {
            return;
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (PracticeBotVisibility.shouldHide(ownerId, viewer.getUniqueId())) {
                bot.body().hideFrom(viewer);
            } else {
                bot.body().showTo(viewer);
            }
        }
    }

    /** Hides a bot from a viewer; no-op for nulls and for the bot's owner. */
    @Override
    public void hideBotFrom(PracticeBot bot, Player viewer) {
        if (bot == null || viewer == null || manager == null || manager.plugin() == null
                || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        PracticeSession owner = manager.sessionOfBot(bot.uuid());
        UUID ownerId = owner == null ? null : owner.ownerId();
        if (!PracticeBotVisibility.shouldHide(ownerId, viewer.getUniqueId())) {
            return;
        }
        bot.body().hideFrom(viewer);
    }

    /** Shows a bot to a viewer; no-op for nulls. */
    @Override
    public void showBotTo(PracticeBot bot, Player viewer) {
        if (bot == null || viewer == null || manager == null || manager.plugin() == null
                || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        bot.body().showTo(viewer);
    }

    private static void destroyQuietly(NPC npc) {
        if (npc != null) {
            try {
                npc.destroy();
            } catch (Exception ignored) {
                // best-effort rollback; the caller warning still records the failure
            }
        }
    }

    private static String truncate(String value, int max) {
        String text = value == null || value.isBlank() ? "PracticeBot" : value;
        return text.length() <= max ? text : text.substring(0, max);
    }
}
