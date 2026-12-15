package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotBackendSelectorTest {

    @Test
    void autoSelectsCitizensWhenInstalledEnabledAndSupported() {
        assertEquals(BotBackend.CITIZENS,
                BotBackendSelector.decide(BotBackend.AUTO, "26.3", true, true).backend());
        assertEquals(BotBackend.CITIZENS,
                BotBackendSelector.decide(BotBackend.AUTO, "26.4", true, true).backend());
        assertEquals(BotBackend.CITIZENS,
                BotBackendSelector.decide(BotBackend.CITIZENS, "26.3", true, true).backend());
    }

    @Test
    void autoFallsBackOffSupportedRange() {
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.AUTO, "1.21.11", true, true).backend());
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.AUTO, "26.2", true, true).backend());
    }

    @Test
    void absentCitizensFallsBackWithReason() {
        var absent = BotBackendSelector.decide(BotBackend.CITIZENS, "26.3", false, false);
        assertEquals(BotBackend.MANNEQUIN, absent.backend());
        assertTrue(absent.reason().contains("not installed"));
    }

    @Test
    void mannequinRequestedAlwaysWins() {
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.MANNEQUIN, "26.3", true, true).backend());
    }

    @Test
    void citizensRangeIsIntersectedWithThePvpCoreRange() {
        assertEquals(BotBackend.CITIZENS,
                BotBackendSelector.decide(BotBackend.AUTO, "26.4", true, true).backend());
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.AUTO, "26.5", true, true).backend());
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.AUTO, "1.21.11", true, true).backend());
    }
}
