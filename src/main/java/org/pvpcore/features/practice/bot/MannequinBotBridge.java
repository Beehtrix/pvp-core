package org.pvpcore.features.practice.bot;

import org.bukkit.Material;
import org.bukkit.entity.Mannequin;
import org.bukkit.inventory.EquipmentSlot;
import org.pvpcore.features.practice.PracticeManager;

/**
 * Bridge primitives for the mannequin bot, used by {@link PracticeBot}.
 * Spawn/remove wiring lands with the bridge replacement; these calls are
 * null-safe no-ops until a mannequin exists.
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
        if (mannequin != null && mannequin.isValid()) {
            mannequin.setActiveItemRemainingTime(1);
        }
    }

    public void setHeadRotation(PracticeBot bot, float yaw) {
        Mannequin mannequin = bot == null ? null : bot.mannequin();
        if (mannequin != null && mannequin.isValid()) {
            mannequin.setRotation(yaw, mannequin.getLocation().getPitch());
        }
    }
}
