package org.pvpcore.features.kits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.pvpcore.util.kits.Serializer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemPurgeServiceTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void removesTheTargetItem() throws Exception {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[]{
                new ItemStack(Material.STONE), new ItemStack(Material.DIAMOND)});

        ItemPurgeService.PurgeIntent intent = ItemPurgeService.process(data, Material.STONE);

        assertEquals(ItemPurgeService.Action.WRITE, intent.action());
        assertEquals(1, intent.removed());
    }

    @Test
    void emptyResultIsADelete() throws Exception {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[]{new ItemStack(Material.STONE)});

        assertEquals(ItemPurgeService.Action.DELETE, ItemPurgeService.process(data, Material.STONE).action());
    }

    @Test
    void truncatedDataIsRejectedInsteadOfSalvaged() {
        byte[] bytes = java.util.Base64.getDecoder().decode(
                Serializer.itemStackArrayToBase64(new ItemStack[]{new ItemStack(Material.STONE)}));
        String data = java.util.Base64.getEncoder()
                .encodeToString(java.util.Arrays.copyOf(bytes, bytes.length - 3));

        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class,
                () -> ItemPurgeService.process(data, Material.STONE));
    }

    @Test
    void noMatchIsNoOp() throws Exception {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[]{new ItemStack(Material.DIAMOND)});

        assertEquals(ItemPurgeService.Action.NONE, ItemPurgeService.process(data, Material.STONE).action());
    }
}
