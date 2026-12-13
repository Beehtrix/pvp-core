package org.pvpcore.util.kits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Regression for KIT2-15: one corrupt item length must not wipe the rest of the kit. */
class SerializerTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void corruptItemLengthKeepsEarlierItems() throws Exception {
        ItemStack[] original = {
                new ItemStack(Material.DIAMOND_SWORD),
                new ItemStack(Material.IRON_PICKAXE),
                new ItemStack(Material.GOLDEN_APPLE)
        };
        byte[] bytes = Base64.getDecoder().decode(Serializer.itemStackArrayToBase64(original));

        DataInputStream reader = new DataInputStream(new ByteArrayInputStream(bytes));
        reader.readInt(); // array length
        int firstLength = reader.readInt();
        int secondLengthOffset = 4 + 4 + firstLength;
        ByteBuffer.wrap(bytes).putInt(secondLengthOffset, 10 * 1024 * 1024 + 1);

        ItemStack[] decoded = Serializer.itemStackArrayFromBase64(Base64.getEncoder().encodeToString(bytes));

        assertEquals(3, decoded.length);
        assertEquals(Material.DIAMOND_SWORD, decoded[0].getType(),
                "valid items before the corruption must survive");
    }

    @Test
    void strictValidationRejectsGarbageBlob() {
        assertThrows(java.io.IOException.class,
                () -> Serializer.validateItemArrayStrict("deleted"));
        assertThrows(java.io.IOException.class,
                () -> Serializer.validateItemArrayStrict("!!!not-base64!!!"));
    }

    @Test
    void structuralValidationRejectsWrongSlotCount() {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[30]);
        assertThrows(java.io.IOException.class,
                () -> Serializer.validateItemArrayStructure(data, 41));
    }

    @Test
    void structuralValidationAcceptsTheExpectedSlotCount() throws Exception {
        String data = Serializer.itemStackArrayToBase64(new ItemStack[41]);
        Serializer.validateItemArrayStructure(data, 41);
    }

    @Test
    void legacyBlobIsValidatedAndDecodedWithItsDimension() throws Exception {
        String data = legacyBlob(41);

        Serializer.validateItemArrayStructure(data, 41);
        assertEquals(41, Serializer.decodeItemArrayStrict(data, 41).length);
        assertThrows(java.io.IOException.class,
                () -> Serializer.validateItemArrayStructure(data, 27));
    }

    private static String legacyBlob(int size) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (org.bukkit.util.io.BukkitObjectOutputStream oos =
                     new org.bukkit.util.io.BukkitObjectOutputStream(out)) {
            oos.writeInt(size);
            // Null slots keep this a framing/dimension test; MockBukkit's ItemStack subclass is
            // deliberately not in the production legacy allowlist.
            for (int i = 0; i < size; i++) oos.writeObject(null);
        }
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    @Test
    void strictValidationAcceptsValidBlob() throws Exception {
        ItemStack[] original = { new ItemStack(Material.DIAMOND), new ItemStack(Material.AIR) };
        String blob = Serializer.itemStackArrayToBase64(original);
        Serializer.validateItemArrayStrict(blob); // must not throw
    }
}
