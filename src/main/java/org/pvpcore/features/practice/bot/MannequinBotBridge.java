package org.pvpcore.features.practice.bot;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.PracticeModule;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.UUID;

/**
 * Bridge primitives for the mannequin bot, used by {@link PracticeBot}.
 * Server thread only; availability depends only on the Mannequin API being
 * present at the 1.21.11 floor — no PacketEvents or NMS requirement.
 */
public class MannequinBotBridge implements PracticeBotBridge {

    /** Vanilla shield max use duration in ticks. */
    public static final int SHIELD_MAX_USE_TICKS = 72000;

    // Remaining-time target while raised: elapsed = SHIELD_BLOCK_DELAY_TICKS engages
    // blocking (spike-verified), but the use-item will not expire for ~71995 ticks.
    // A remaining of 1 expired between per-tick nudges, dropping the raise.
    public static final int NUDGE_REMAINING_TICKS =
            SHIELD_MAX_USE_TICKS - PracticeBot.SHIELD_BLOCK_DELAY_TICKS;

    private final PracticeManager manager;

    public MannequinBotBridge(PracticeManager manager) {
        this.manager = manager;
    }

    /** Mannequin API is present at the 1.21.11 floor; no NMS resolution needed. */
    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String unavailableDetail() {
        return "Mannequin API is available at the 1.21.11 floor";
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
        World world = anchor.getWorld();
        UUID uuid = PracticeBot.uuidFor(session.ownerId(), session.gridSlot());
        String name = truncate(manager.config() == null ? null : manager.config().botName(), 16);
        boolean immovable = session.settings() == null || !session.settings().isKnockbackEnabled();
        Mannequin mannequin = world.spawn(anchor, Mannequin.class, CreatureSpawnEvent.SpawnReason.CUSTOM,
                false, m -> {
                    m.setPersistent(false);
                    m.setVisibleByDefault(false);
                    m.setDescription(null);
                    m.setProfile(ResolvableProfile.resolvableProfile().uuid(uuid).name(name).build());
                    m.setImmovable(immovable);
                    // No equipment drop chances here: drop-chance setters reject non-Mob
                    // entities and a Mannequin is not a Mob. Gear-not-scattered on death
                    // is guaranteed by PracticeListener clearing EntityDeathEvent drops.
                });
        if (mannequin == null) {
            return null;
        }
        PracticeBot bot = new PracticeBot(uuid, mannequin.getEntityId(), mannequin.getUniqueId(),
                new MannequinBotBody(mannequin, manager.plugin()), anchor);
        bot.setBridge(this);
        bot.setSettings(session.settings());
        bot.setOwnerId(session.ownerId());
        bot.setPlugin(manager.plugin());
        // Before registerBot: the first damage event must already see the LoginCore exemption.
        PracticeModule.markPracticeBot(manager.plugin(), mannequin);
        // Registry before setBot: listeners can recognise the bot from the first event.
        manager.registerBot(bot);
        session.setBot(bot);
        try {
            syncVisibility(bot, session.ownerId());
            if (session.settings() != null) {
                bot.applyKit(session.settings().kitContents());
            }
        } catch (Exception failure) {
            try {
                if (mannequin.isValid()) {
                    mannequin.remove();
                }
            } catch (Exception ignored) {
                // best-effort rollback; the warning below still records the failure
            }
            manager.unregisterBot(bot);
            session.setBot(null);
            if (manager.plugin() != null) {
                manager.plugin().getLogger().warning("practice: bot spawn wiring failed for owner "
                        + session.ownerId() + ": " + failure.getMessage());
            }
            return null;
        }
        return bot;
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
        LivingEntity entity = bot == null ? null : bot.entity();
        if (bot == null || bot.body() == null || entity == null || !entity.isValid()) {
            return;
        }
        if (using) {
            var equipment = entity.getEquipment();
            boolean offhandShield = equipment != null
                    && equipment.getItemInOffHand() != null
                    && equipment.getItemInOffHand().getType() == Material.SHIELD;
            bot.body().startUsing(offhandShield ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND);
            sustainActiveItem(entity);
        } else {
            bot.body().stopUsing();
        }
    }

    /** Per-tick while raised: keeps used-ticks past the block delay without restarting use. */
    @Override
    public void nudgeActiveItem(PracticeBot bot) {
        LivingEntity entity = bot == null ? null : bot.entity();
        if (entity == null || !entity.isValid()) {
            return;
        }
        var active = entity.getActiveItem();
        if (active != null && active.getType() == Material.SHIELD
                && entity.getActiveItemRemainingTime() <= PracticeBot.SHIELD_BLOCK_DELAY_TICKS) {
            sustainActiveItem(entity);
        }
    }

    /**
     * Sets remaining time to maxUse - block delay: elapsed ticks reach the delay
     * (blocking engages) while the use-item stays alive for ~maxUse ticks.
     * Falls back to {@link #SHIELD_MAX_USE_TICKS} when the read is unavailable/tiny.
     */
    private static void sustainActiveItem(LivingEntity entity) {
        int maxUse = SHIELD_MAX_USE_TICKS;
        try {
            int remaining = entity.getActiveItemRemainingTime();
            if (remaining > PracticeBot.SHIELD_BLOCK_DELAY_TICKS) {
                maxUse = remaining;
            }
        } catch (RuntimeException ignored) {
            // fall back to the vanilla shield duration
        }
        entity.setActiveItemRemainingTime(maxUse - PracticeBot.SHIELD_BLOCK_DELAY_TICKS);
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

    private static String truncate(String value, int max) {
        String text = value == null || value.isBlank() ? "PracticeBot" : value;
        return text.length() <= max ? text : text.substring(0, max);
    }
}
