package org.pvpcore.features.practice.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotInventoryMappingTest {

    private ServerMock server;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void starterKitHasExactPinnedContents() {
        ItemStack[] kit = BotInventoryMapping.starterKit();
        assertEquals(41, kit.length);
        assertEquals(Material.NETHERITE_SWORD, kit[0].getType());
        assertEquals(Material.SHIELD, kit[40].getType());
        assertEquals(Material.NETHERITE_HELMET, kit[39].getType());
        assertEquals(Material.NETHERITE_BOOTS, kit[36].getType());
        assertEquals(16, kit[2].getAmount());
        assertEquals(2, kit[9].getAmount());
        assertEquals(Material.TOTEM_OF_UNDYING, kit[9].getType());
        assertEquals(Material.SPLASH_POTION, kit[3].getType());
        assertNull(kit[6]);
    }

    @Test
    void reserveAndEquipmentAreDisjointAndRoundTrip() {
        Player p = server.addPlayer();
        ItemStack[] kit = BotInventoryMapping.starterKit();
        ItemStack[] reserve = BotInventoryMapping.reserveOf(kit);
        assertEquals(35, reserve.length);
        assertEquals(Material.BOW, reserve[0].getType());
        BotInventoryMapping.applyToEquipment(p.getEquipment(), kit);
        ItemStack[] back = BotInventoryMapping.templateOf(reserve, p.getEquipment());
        assertEquals(Material.NETHERITE_SWORD, back[0].getType());
        assertEquals(Material.TOTEM_OF_UNDYING, back[9].getType());
        assertEquals(2, back[9].getAmount());
        assertEquals(Material.SHIELD, back[40].getType());
        reserve[0] = new ItemStack(Material.STONE);
        assertEquals(Material.BOW, back[1].getType());
    }

    @Test
    void emptyTemplateDetected() {
        assertTrue(BotInventoryMapping.isEmpty(new ItemStack[41]));
        assertFalse(BotInventoryMapping.isEmpty(BotInventoryMapping.starterKit()));
    }

    @Test
    void nullAndShortTemplatesAreSafe() {
        // null template -> 35 all-null reserve slots
        ItemStack[] fromNull = BotInventoryMapping.reserveOf(null);
        assertEquals(35, fromNull.length);
        for (ItemStack stack : fromNull) {
            assertNull(stack);
        }
        // exactly MAIN_SLOTS (36): indices 1..35 readable, all null here
        ItemStack[] from36 = BotInventoryMapping.reserveOf(new ItemStack[36]);
        assertEquals(35, from36.length);
        for (ItemStack stack : from36) {
            assertNull(stack);
        }
        // shorter than MAIN_SLOTS -> all-null reserve (early return)
        ItemStack[] from10 = BotInventoryMapping.reserveOf(new ItemStack[10]);
        assertEquals(35, from10.length);
        for (ItemStack stack : from10) {
            assertNull(stack);
        }
        // null equipment / null template paths must not throw
        BotInventoryMapping.applyToEquipment(null, BotInventoryMapping.starterKit());
        Player p = server.addPlayer();
        BotInventoryMapping.applyToEquipment(p.getEquipment(), null); // must not throw
        ItemStack[] kit = BotInventoryMapping.templateOf(null, null);
        assertEquals(41, kit.length);
        for (ItemStack stack : kit) {
            assertNull(stack);
        }
        assertTrue(BotInventoryMapping.isEmpty(null));
    }
}
