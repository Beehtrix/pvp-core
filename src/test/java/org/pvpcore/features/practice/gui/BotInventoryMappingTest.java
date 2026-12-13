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
    void mapsThe41SlotsToPlayerInventory() {
        Player player = server.addPlayer();
        ItemStack[] kit = new ItemStack[41];
        kit[0] = new ItemStack(Material.DIAMOND_SWORD);
        kit[36] = new ItemStack(Material.IRON_BOOTS);
        kit[37] = new ItemStack(Material.IRON_LEGGINGS);
        kit[38] = new ItemStack(Material.IRON_CHESTPLATE);
        kit[39] = new ItemStack(Material.IRON_HELMET);
        kit[40] = new ItemStack(Material.SHIELD);
        BotInventoryMapping.applyKit(player.getInventory(), kit);
        assertEquals(Material.DIAMOND_SWORD, player.getInventory().getItem(0).getType());
        assertEquals(Material.IRON_BOOTS, player.getInventory().getBoots().getType());
        assertEquals(Material.SHIELD, player.getInventory().getItemInOffHand().getType());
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
}
