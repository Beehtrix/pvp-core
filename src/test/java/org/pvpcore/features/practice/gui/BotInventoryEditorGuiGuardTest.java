package org.pvpcore.features.practice.gui;

import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotInventoryEditorGuiGuardTest {

    @Test
    void templateActionsThatCouldDuplicateItemsAreForbidden() {
        assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.HOTBAR_MOVE_AND_READD, ClickType.LEFT));
        assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.COLLECT_TO_CURSOR, ClickType.LEFT));
        assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.MOVE_TO_OTHER_INVENTORY, ClickType.SHIFT_LEFT));
        assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.HOTBAR_SWAP, ClickType.NUMBER_KEY));
        assertTrue(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.SWAP_WITH_CURSOR, ClickType.SWAP_OFFHAND));
        assertFalse(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.PLACE_ALL, ClickType.LEFT));
        assertFalse(BotInventoryEditorGui.isForbiddenTemplateAction(
                InventoryAction.PICKUP_ALL, ClickType.LEFT));
    }
}
