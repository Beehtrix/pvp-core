package org.pvpcore.features.kits.data;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.pvpcore.util.kits.Serializer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class KitRoomPagesTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void missingAndDeletedPagesAreEmpty() {
        assertInstanceOf(KitRoomPages.Missing.class, KitRoomPages.decode(null));
        assertInstanceOf(KitRoomPages.Missing.class, KitRoomPages.decode("!delete"));
    }

    @Test
    void validPageDecodes() {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[45]);
        KitRoomPages.Result result = KitRoomPages.decode(data);
        assertEquals(45, assertInstanceOf(KitRoomPages.Contents.class, result).items().length);
    }

    @Test
    void corruptPageIsNotMissing() {
        String wrongSize = Serializer.itemStackArrayToBase64(new ItemStack[30]);
        assertInstanceOf(KitRoomPages.Corrupt.class, KitRoomPages.decode(wrongSize));
        assertInstanceOf(KitRoomPages.Corrupt.class, KitRoomPages.decode("!!!not-base64!!!"));
    }

    @Test
    void legacyPageStillDecodes() throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (org.bukkit.util.io.BukkitObjectOutputStream oos =
                     new org.bukkit.util.io.BukkitObjectOutputStream(out)) {
            oos.writeInt(45);
            for (int i = 0; i < 45; i++) oos.writeObject(null);
        }
        String data = java.util.Base64.getEncoder().encodeToString(out.toByteArray());
        KitRoomPages.Result result = KitRoomPages.decode(data);
        assertEquals(45, assertInstanceOf(KitRoomPages.Contents.class, result).items().length);
        assertEquals(null, ((KitRoomPages.Contents) result).items()[0]);
        assertEquals(Material.AIR, ((KitRoomPages.Contents) result).items()[0] == null
                ? Material.AIR : ((KitRoomPages.Contents) result).items()[0].getType());
    }
}
