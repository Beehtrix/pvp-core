package org.pvpcore.features.practice.model;

import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotHandsTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test void shieldWinsAContestedHand() {
        BotHands.Layout l = BotHands.resolve(BotHand.MAINHAND, BotHand.MAINHAND, false, true, true, true);
        assertEquals(EquipmentSlot.HAND, l.shieldHand());
        assertEquals(EquipmentSlot.OFF_HAND, l.totemHand());
    }

    @Test void doubleTotemForcesTheShieldOff() {
        BotHands.Layout l = BotHands.resolve(BotHand.AUTO, BotHand.OFFHAND, true, true, true, true);
        assertNull(l.shieldHand());
        assertTrue(l.totemBothHands());
    }

    @Test void defaultsPreserveOffhandShieldAndPoppedTotem() {
        BotHands.Layout l = BotHands.resolve(BotHand.AUTO, BotHand.AUTO, false, true, true, true);
        assertEquals(EquipmentSlot.OFF_HAND, l.shieldHand());
        assertEquals(EquipmentSlot.OFF_HAND, BotHands.refillHand(l, EquipmentSlot.OFF_HAND));
        assertEquals(EquipmentSlot.HAND, BotHands.refillHand(l, EquipmentSlot.HAND));
    }

    @Test void shieldInMainhandSwapsTemplateSlots() {
        ItemStack[] kit = new ItemStack[41];
        kit[40] = new ItemStack(Material.SHIELD);
        ItemStack[] applied = BotHands.applyToTemplate(kit,
                new BotHands.Layout(null, EquipmentSlot.HAND, false));
        assertEquals(Material.SHIELD, applied[0].getType());
    }

    @Test void parseFallsBackToAuto() {
        assertEquals(BotHand.AUTO, BotHand.parse(null));
        assertEquals(BotHand.AUTO, BotHand.parse("  "));
        assertEquals(BotHand.AUTO, BotHand.parse("nonsense"));
        assertEquals(BotHand.MAINHAND, BotHand.parse("mainhand"));
        assertEquals(BotHand.OFFHAND, BotHand.parse("Offhand"));
    }

    @Test void explicitTotemHandWinsRefillAndBothRefillsPopped() {
        BotHands.Layout explicit = BotHands.resolve(BotHand.OFFHAND, BotHand.MAINHAND, false, true, true, true);
        assertEquals(EquipmentSlot.OFF_HAND, BotHands.refillHand(explicit, EquipmentSlot.HAND));
        BotHands.Layout both = BotHands.resolve(BotHand.AUTO, BotHand.AUTO, true, true, true, true);
        assertEquals(EquipmentSlot.HAND, BotHands.refillHand(both, EquipmentSlot.HAND));
        assertEquals(EquipmentSlot.OFF_HAND, BotHands.refillHand(both, EquipmentSlot.OFF_HAND));
    }
}
