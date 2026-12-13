package org.pvpcore.features.kits;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.pvpcore.config.kits.ItemFilterRules;
import org.pvpcore.util.kits.KitSlots;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemFilterWhitelistTest {

    @BeforeEach void setUp() { MockBukkit.mock(); }
    @AfterEach void tearDown() { MockBukkit.unmock(); }

    private static ItemFilter kitRoomOnlyFilter() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("item-filter.enabled", true);
        config.set("item-filter.kit-room-only", true);
        return new ItemFilter(ItemFilterRules.parse(config), null);
    }

    private static void whitelist(ItemFilter filter, Material... materials) {
        ItemStack[] page = new ItemStack[materials.length];
        for (int i = 0; i < materials.length; i++) page[i] = new ItemStack(materials[i]);
        filter.addToWhitelist(List.<ItemStack[]>of(page));
    }

    @Test
    void whitelistIsPerInstance() {
        ItemFilter a = kitRoomOnlyFilter();
        ItemFilter b = kitRoomOnlyFilter();
        whitelist(a, Material.DIAMOND_SWORD);
        assertTrue(a.isReady());
        assertFalse(b.isReady());
    }

    @Test
    void newInstanceDoesNotClearExistingWhitelist() {
        ItemFilter a = kitRoomOnlyFilter();
        whitelist(a, Material.DIAMOND_SWORD);
        ItemFilter b = kitRoomOnlyFilter();
        assertTrue(a.isReady());
        assertFalse(b.isReady());
    }

    @Test
    void isReadyFollowsWhitelistEmptiness() {
        ItemFilter filter = kitRoomOnlyFilter();
        assertFalse(filter.isReady());
        whitelist(filter, Material.STONE);
        assertTrue(filter.isReady());
        filter.clearWhitelist();
        assertFalse(filter.isReady());
    }

    @Test
    void parseSlotSuffixBounds() {
        assertEquals(1, KitSlots.parseSlotSuffix("1"));
        assertEquals(99, KitSlots.parseSlotSuffix("99"));
        assertNull(KitSlots.parseSlotSuffix("0"));
        assertNull(KitSlots.parseSlotSuffix("00"));
        assertNull(KitSlots.parseSlotSuffix("100"));
        assertNull(KitSlots.parseSlotSuffix(""));
        assertNull(KitSlots.parseSlotSuffix(null));
        assertNull(KitSlots.parseSlotSuffix("1a"));
    }
}
