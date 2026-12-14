package org.pvpcore.features.practice.bot;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.features.practice.model.RegearMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotDecisionsTest {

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
    void regearModesDecideIndependently() {
        assertFalse(BotDecisions.shouldRegear(RegearMode.ON_DEATH, 20, 6, 999_999)); // death path owns it
        assertFalse(BotDecisions.shouldRegear(RegearMode.IDLE_3S, 20, 6, 2_999));
        assertTrue(BotDecisions.shouldRegear(RegearMode.IDLE_3S, 20, 6, 3_000));
        assertTrue(BotDecisions.shouldRegear(RegearMode.THRESHOLD, 5.9, 6, 0));
        assertFalse(BotDecisions.shouldRegear(RegearMode.THRESHOLD, 6.0, 6, 0));
        assertFalse(BotDecisions.shouldRegear(RegearMode.OFF, 1, 6, 999_999));
    }

    @Test
    void totemSourceSearchesReserveOnly() {
        ItemStack[] reserve = new ItemStack[35];
        reserve[8] = new ItemStack(Material.TOTEM_OF_UNDYING, 2);
        assertEquals(8, BotDecisions.totemSourceInReserve(reserve));
        assertEquals(BotDecisions.NO_TOTEM, BotDecisions.totemSourceInReserve(new ItemStack[35]));
        assertEquals(BotDecisions.NO_TOTEM, BotDecisions.totemSourceInReserve(null));
    }

    @Test
    void shieldStunNeverRefreshesWhileStunned() {
        long until = BotDecisions.shieldDisabledUntilTick(100, 5.0);
        assertEquals(200, until);
        assertTrue(BotDecisions.shieldStunApplies(true, 100, 100));   // first stun lands
        assertFalse(BotDecisions.shieldStunApplies(true, 150, until)); // already stunned/fixed expiry guard
        assertFalse(BotDecisions.shieldStunApplies(false, 300, until)); // not blocking -> no stun
        assertTrue(BotDecisions.shieldStunApplies(true, 300, until));   // recovered
    }

    @Test
    void regenDueOnlyWhenEnabledHurtAndPeriodElapsed() {
        assertTrue(BotDecisions.regenDue(true, 19, 20, 80, 80));
        assertFalse(BotDecisions.regenDue(true, 19, 20, 79, 80));
        assertFalse(BotDecisions.regenDue(false, 19, 20, 80, 80));
        assertFalse(BotDecisions.regenDue(true, 20, 20, 80, 80));
        assertFalse(BotDecisions.regenDue(true, 0, 20, 80, 80)); // dead-but-ticking: never resurrect
        assertEquals(80, BotDecisions.REGEN_PERIOD_TICKS);
    }

    @Test
    void totemRefillDelayIsNeverSynchronousInsideTheResurrectEvent() {
        // Regression (live smoke #5): at ping 0 a synchronous in-event refill hit
        // refillTotem's isValid() guard (mannequin at 0 HP mid-event) and was dropped.
        assertEquals(1, BotDecisions.totemRefillDelayTicks(0));
        assertEquals(1, BotDecisions.totemRefillDelayTicks(1));
        assertEquals(1, BotDecisions.totemRefillDelayTicks(50));
        assertEquals(2, BotDecisions.totemRefillDelayTicks(51));
        assertEquals(2, BotDecisions.totemRefillDelayTicks(100));
    }

    @Test
    void totemRefillSkipsAfterRegearOrWhenHandAlreadyRestored() {
        assertTrue(BotDecisions.shouldRefillTotem(7, 7, false));
        assertFalse(BotDecisions.shouldRefillTotem(7, 8, false)); // kit applied during delay
        assertFalse(BotDecisions.shouldRefillTotem(7, 7, true));  // hand already holds a totem
        assertFalse(BotDecisions.shouldRefillTotem(7, 8, true));
    }

    @Test
    void takeTotemFromReserveDecrementsExactlyOncePerCall() {
        ItemStack[] reserve = new ItemStack[35];
        reserve[8] = new ItemStack(Material.TOTEM_OF_UNDYING, 2);
        assertEquals(8, BotDecisions.takeTotemFromReserve(reserve));
        assertEquals(1, reserve[8].getAmount());
        assertEquals(8, BotDecisions.takeTotemFromReserve(reserve));
        assertNull(reserve[8]);
        assertEquals(BotDecisions.NO_TOTEM, BotDecisions.takeTotemFromReserve(reserve));
        assertEquals(BotDecisions.NO_TOTEM, BotDecisions.takeTotemFromReserve(null));
        assertEquals(BotDecisions.NO_TOTEM, BotDecisions.takeTotemFromReserve(new ItemStack[0]));
    }
}
