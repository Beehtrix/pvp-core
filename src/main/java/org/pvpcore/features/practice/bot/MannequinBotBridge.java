package org.pvpcore.features.practice.bot;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.UUID;

/**
 * Bridge primitives for the mannequin bot, used by {@link PracticeBot}.
 * Server thread only; availability depends only on the Mannequin API being
 * present at the 1.21.11 floor — no PacketEvents or NMS requirement.
 */
public class MannequinBotBridge {

    private final PracticeManager manager;

    public MannequinBotBridge(PracticeManager manager) {
        this.manager = manager;
    }

    /** Mannequin API is present at the 1.21.11 floor; no NMS resolution needed. */
    public boolean isAvailable() {
        return true;
    }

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
                    var equipment = m.getEquipment();
                    if (equipment != null) {
                        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND,
                                EquipmentSlot.OFF_HAND, EquipmentSlot.FEET, EquipmentSlot.LEGS,
                                EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
                            equipment.setDropChance(slot, 0f);
                        }
                    }
                });
        PracticeBot bot = new PracticeBot(uuid, mannequin.getEntityId(), mannequin.getUniqueId(),
                mannequin, anchor);
        bot.setBridge(this);
        bot.setSettings(session.settings());
        bot.setOwnerId(session.ownerId());
        bot.setPlugin(manager.plugin());
        // Registry before setBot: listeners can recognise the bot from the first event.
        manager.registerBot(bot);
        session.setBot(bot);
        if (manager.plugin() != null) {
            Player owner = Bukkit.getPlayer(session.ownerId());
            if (owner != null && owner.isOnline()) {
                owner.showEntity(manager.plugin(), mannequin);
            }
        }
        if (session.settings() != null) {
            bot.applyKit(session.settings().kitContents());
        }
        return bot;
    }

    public void remove(PracticeBot bot) {
        if (bot == null) {
            return;
        }
        try {
            Mannequin mannequin = bot.mannequin();
            if (mannequin != null && mannequin.isValid()) {
                mannequin.remove();
            }
        } finally {
            if (manager != null) {
                manager.unregisterBot(bot);
            }
        }
    }

    public void setUsingShield(PracticeBot bot, boolean using) {
        Mannequin mannequin = bot == null ? null : bot.mannequin();
        if (mannequin == null || !mannequin.isValid()) {
            return;
        }
        if (using) {
            var equipment = mannequin.getEquipment();
            boolean offhandShield = equipment != null
                    && equipment.getItemInOffHand() != null
                    && equipment.getItemInOffHand().getType() == Material.SHIELD;
            mannequin.startUsingItem(offhandShield ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND);
            mannequin.setActiveItemRemainingTime(1);
        } else {
            mannequin.clearActiveItem();
        }
    }

    /** Per-tick while raised: keeps used-ticks past the block delay without restarting use. */
    public void nudgeActiveItem(PracticeBot bot) {
        Mannequin mannequin = bot == null ? null : bot.mannequin();
        if (mannequin == null || !mannequin.isValid()) {
            return;
        }
        var active = mannequin.getActiveItem();
        if (active != null && active.getType() == Material.SHIELD) {
            mannequin.setActiveItemRemainingTime(1);
        }
    }

    public void setHeadRotation(PracticeBot bot, float yaw) {
        Mannequin mannequin = bot == null ? null : bot.mannequin();
        if (mannequin != null && mannequin.isValid()) {
            mannequin.setRotation(yaw, mannequin.getLocation().getPitch());
        }
    }

    /** Hides a bot from a viewer; no-op for nulls and for the bot's owner. */
    public void hideBotFrom(PracticeBot bot, Player viewer) {
        if (bot == null || viewer == null || manager == null || manager.plugin() == null
                || bot.mannequin() == null || !bot.mannequin().isValid()) {
            return;
        }
        PracticeSession owner = manager.sessionOfBot(bot.uuid());
        if (owner != null && owner.ownerId().equals(viewer.getUniqueId())) {
            return;
        }
        viewer.hideEntity(manager.plugin(), bot.mannequin());
    }

    private static String truncate(String value, int max) {
        String text = value == null || value.isBlank() ? "PracticeBot" : value;
        return text.length() <= max ? text : text.substring(0, max);
    }
}
