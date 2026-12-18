package org.pvpcore.features.practice.model;

import org.bukkit.inventory.EquipmentSlot;

/** Configurable hand assignment for the practice bot's shield/totem. */
public enum BotHand {
    AUTO, MAINHAND, OFFHAND;

    /** Null/blank/unknown -> {@link #AUTO}. */
    public static BotHand parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return AUTO;
        }
        return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "mainhand", "main-hand", "main_hand" -> MAINHAND;
            case "offhand", "off-hand", "off_hand" -> OFFHAND;
            default -> AUTO;
        };
    }

    /** HAND/OFF_HAND, or null for {@link #AUTO} (layout resolves the default). */
    public EquipmentSlot slot() {
        return switch (this) {
            case MAINHAND -> EquipmentSlot.HAND;
            case OFFHAND -> EquipmentSlot.OFF_HAND;
            case AUTO -> null;
        };
    }
}
