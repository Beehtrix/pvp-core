package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PracticeBotIdentityTest {

    @Test
    void botUuidIsStablePerOwnerAndSlot() {
        UUID owner = UUID.randomUUID();
        assertEquals(PracticeBot.uuidFor(owner, 0), PracticeBot.uuidFor(owner, 0));
        assertNotEquals(PracticeBot.uuidFor(owner, 0), PracticeBot.uuidFor(owner, 1));
        assertNotEquals(PracticeBot.uuidFor(owner, 0), PracticeBot.uuidFor(UUID.randomUUID(), 0));
    }

    @Test
    void shieldBlockDelayConstantIsFiveTicks() {
        assertEquals(5, PracticeBot.SHIELD_BLOCK_DELAY_TICKS);
    }

    @Test
    void shieldSustainRemainingDerivesFromMaxUseMinusDelay() {
        assertEquals(72000, MannequinBotBridge.SHIELD_MAX_USE_TICKS);
        assertEquals(MannequinBotBridge.SHIELD_MAX_USE_TICKS - PracticeBot.SHIELD_BLOCK_DELAY_TICKS,
                MannequinBotBridge.NUDGE_REMAINING_TICKS);
        assertEquals(71995, MannequinBotBridge.NUDGE_REMAINING_TICKS);
    }
}
