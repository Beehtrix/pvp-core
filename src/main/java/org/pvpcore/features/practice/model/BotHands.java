package org.pvpcore.features.practice.model;

import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Pure hand resolution for the practice bot: shield wins a contested hand, double totem forces the shield off. */
public final class BotHands {

    public record Layout(EquipmentSlot totemHand, EquipmentSlot shieldHand, boolean totemBothHands) {
    }

    private BotHands() {
    }

    public static Layout resolve(BotHand totem, BotHand shield, boolean doubleTotem,
                                 boolean autoTotem, boolean autoShield, boolean kitHasShield) {
        BotHand totemSetting = totem == null ? BotHand.AUTO : totem;
        BotHand shieldSetting = shield == null ? BotHand.AUTO : shield;
        boolean both = doubleTotem && autoTotem;

        EquipmentSlot shieldHand;
        if (!autoShield || both) {
            shieldHand = null;
        } else {
            shieldHand = shieldSetting.slot();
            if (shieldHand == null) {
                shieldHand = kitHasShield ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
            }
        }

        EquipmentSlot totemHand;
        if (both) {
            totemHand = null;
        } else {
            totemHand = autoTotem ? totemSetting.slot() : null;
            if (totemHand != null && totemHand.equals(shieldHand)) {
                totemHand = totemHand == EquipmentSlot.HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
            }
        }
        return new Layout(totemHand, shieldHand, both);
    }

    /** Both-hands refills the popped hand; an explicit totem hand refills itself; AUTO refills the popped hand. */
    public static EquipmentSlot refillHand(Layout layout, EquipmentSlot poppedHand) {
        if (layout == null || layout.totemBothHands()) {
            return poppedHand;
        }
        return layout.totemHand() != null ? layout.totemHand() : poppedHand;
    }

    /**
     * Normalizes a 41-slot template (main hand slot 0, offhand slot 40) once so the
     * shield/totem sit in their resolved hands. Short/null templates pass through;
     * the caller's array is never mutated.
     */
    public static ItemStack[] applyToTemplate(ItemStack[] template41, Layout layout) {
        if (template41 == null || template41.length <= BotSettings.OFFHAND_SLOT || layout == null) {
            return template41;
        }
        ItemStack[] copy = template41.clone();
        if (layout.shieldHand() == EquipmentSlot.HAND && isType(copy[BotSettings.OFFHAND_SLOT], Material.SHIELD)) {
            swap(copy, 0, BotSettings.OFFHAND_SLOT);
        }
        if (layout.totemHand() == EquipmentSlot.OFF_HAND
                && isType(copy[0], Material.TOTEM_OF_UNDYING)
                && !isType(copy[BotSettings.OFFHAND_SLOT], Material.TOTEM_OF_UNDYING)) {
            swap(copy, 0, BotSettings.OFFHAND_SLOT);
        } else if (layout.totemHand() == EquipmentSlot.HAND
                && isType(copy[BotSettings.OFFHAND_SLOT], Material.TOTEM_OF_UNDYING)
                && !isType(copy[0], Material.TOTEM_OF_UNDYING)) {
            swap(copy, 0, BotSettings.OFFHAND_SLOT);
        }
        return copy;
    }

    private static boolean isType(ItemStack stack, Material type) {
        return stack != null && stack.getType() == type;
    }

    private static void swap(ItemStack[] kit, int a, int b) {
        ItemStack held = kit[a];
        kit[a] = kit[b];
        kit[b] = held;
    }
}
