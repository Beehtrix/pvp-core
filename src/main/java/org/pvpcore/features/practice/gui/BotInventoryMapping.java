package org.pvpcore.features.practice.gui;

import org.bukkit.Material;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.pvpcore.features.practice.model.BotSettings;

/** Translates between the bot's 41-slot kit template and a player inventory. */
public final class BotInventoryMapping {

    public static final int RESERVE_SLOTS = 35;

    private BotInventoryMapping() {
    }

    public static ItemStack[] reserveOf(ItemStack[] template41) {
        ItemStack[] reserve = new ItemStack[RESERVE_SLOTS];
        if (template41 == null || template41.length < BotSettings.MAIN_SLOTS) {
            return reserve;
        }
        for (int i = 0; i < RESERVE_SLOTS; i++) {
            reserve[i] = cloneOrNull(template41[i + 1]);
        }
        return reserve;
    }

    public static void applyToEquipment(EntityEquipment equipment, ItemStack[] template41) {
        if (equipment == null) {
            return;
        }
        equipment.setBoots(cloneOrNull(template41 == null ? null : at(template41, BotSettings.ARMOR_OFFSET)));
        equipment.setLeggings(cloneOrNull(template41 == null ? null : at(template41, BotSettings.ARMOR_OFFSET + 1)));
        equipment.setChestplate(cloneOrNull(template41 == null ? null : at(template41, BotSettings.ARMOR_OFFSET + 2)));
        equipment.setHelmet(cloneOrNull(template41 == null ? null : at(template41, BotSettings.ARMOR_OFFSET + 3)));
        equipment.setItemInMainHand(cloneOrNull(template41 == null ? null : at(template41, 0)));
        equipment.setItemInOffHand(cloneOrNull(template41 == null ? null : at(template41, BotSettings.OFFHAND_SLOT)));
    }

    public static ItemStack[] templateOf(ItemStack[] reserve35, EntityEquipment equipment) {
        ItemStack[] kit = new ItemStack[BotSettings.KIT_SLOTS];
        if (equipment != null) {
            kit[0] = cloneOrNull(equipment.getItemInMainHand());
            kit[BotSettings.ARMOR_OFFSET] = cloneOrNull(equipment.getBoots());
            kit[BotSettings.ARMOR_OFFSET + 1] = cloneOrNull(equipment.getLeggings());
            kit[BotSettings.ARMOR_OFFSET + 2] = cloneOrNull(equipment.getChestplate());
            kit[BotSettings.ARMOR_OFFSET + 3] = cloneOrNull(equipment.getHelmet());
            kit[BotSettings.OFFHAND_SLOT] = cloneOrNull(equipment.getItemInOffHand());
        }
        for (int i = 0; i < RESERVE_SLOTS; i++) {
            kit[i + 1] = cloneOrNull(reserve35 == null ? null : at(reserve35, i));
        }
        return kit;
    }

    public static boolean isEmpty(ItemStack[] template41) {
        if (template41 == null) {
            return true;
        }
        for (ItemStack stack : template41) {
            if (stack != null && !stack.getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    public static ItemStack[] starterKit() {
        ItemStack[] kit = new ItemStack[BotSettings.KIT_SLOTS];
        kit[0] = new ItemStack(Material.NETHERITE_SWORD);
        kit[1] = new ItemStack(Material.BOW);
        kit[2] = new ItemStack(Material.ARROW, 16);
        kit[3] = new ItemStack(Material.SPLASH_POTION, 4);
        kit[4] = new ItemStack(Material.GOLDEN_APPLE, 8);
        kit[5] = new ItemStack(Material.ENDER_PEARL, 4);
        kit[9] = new ItemStack(Material.TOTEM_OF_UNDYING, 2);
        kit[BotSettings.ARMOR_OFFSET] = new ItemStack(Material.NETHERITE_BOOTS);
        kit[BotSettings.ARMOR_OFFSET + 1] = new ItemStack(Material.NETHERITE_LEGGINGS);
        kit[BotSettings.ARMOR_OFFSET + 2] = new ItemStack(Material.NETHERITE_CHESTPLATE);
        kit[BotSettings.ARMOR_OFFSET + 3] = new ItemStack(Material.NETHERITE_HELMET);
        kit[BotSettings.OFFHAND_SLOT] = new ItemStack(Material.SHIELD);
        return kit;
    }

    public static void applyKit(PlayerInventory inventory, ItemStack[] kit41) {
        if (inventory == null) {
            return;
        }
        for (int i = 0; i < BotSettings.MAIN_SLOTS; i++) {
            inventory.setItem(i, cloneOrNull(kit41 == null ? null : at(kit41, i)));
        }
        inventory.setBoots(cloneOrNull(kit41 == null ? null : at(kit41, BotSettings.ARMOR_OFFSET)));
        inventory.setLeggings(cloneOrNull(kit41 == null ? null : at(kit41, BotSettings.ARMOR_OFFSET + 1)));
        inventory.setChestplate(cloneOrNull(kit41 == null ? null : at(kit41, BotSettings.ARMOR_OFFSET + 2)));
        inventory.setHelmet(cloneOrNull(kit41 == null ? null : at(kit41, BotSettings.ARMOR_OFFSET + 3)));
        inventory.setItemInOffHand(cloneOrNull(kit41 == null ? null : at(kit41, BotSettings.OFFHAND_SLOT)));
    }

    public static ItemStack[] fromPlayerInventory(PlayerInventory inventory) {
        ItemStack[] kit = new ItemStack[BotSettings.KIT_SLOTS];
        if (inventory == null) {
            return kit;
        }
        for (int i = 0; i < BotSettings.MAIN_SLOTS; i++) {
            kit[i] = cloneOrNull(inventory.getItem(i));
        }
        kit[BotSettings.ARMOR_OFFSET] = cloneOrNull(inventory.getBoots());
        kit[BotSettings.ARMOR_OFFSET + 1] = cloneOrNull(inventory.getLeggings());
        kit[BotSettings.ARMOR_OFFSET + 2] = cloneOrNull(inventory.getChestplate());
        kit[BotSettings.ARMOR_OFFSET + 3] = cloneOrNull(inventory.getHelmet());
        kit[BotSettings.OFFHAND_SLOT] = cloneOrNull(inventory.getItemInOffHand());
        return kit;
    }

    public static ItemStack cloneOrNull(ItemStack stack) {
        return stack == null ? null : stack.clone();
    }

    private static ItemStack at(ItemStack[] kit, int index) {
        return index < kit.length ? kit[index] : null;
    }
}
