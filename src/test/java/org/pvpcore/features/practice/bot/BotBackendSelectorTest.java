package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotBackendSelectorTest {

    @Test
    void autoSelectsServerPlayerWhenEligible() {
        assertEquals(BotBackend.SERVERPLAYER,
                BotBackendSelector.decide(BotBackend.AUTO, "26.3", true, "ok").backend());
        assertEquals(BotBackend.SERVERPLAYER,
                BotBackendSelector.decide(BotBackend.AUTO, "26.4", true, "ok").backend());
        assertEquals(BotBackend.SERVERPLAYER,
                BotBackendSelector.decide(BotBackend.SERVERPLAYER, "26.3", true, "ok").backend());
    }

    @Test
    void autoFallsBackOffSupportedRange() {
        for (String version : new String[] {"1.21.11", "26.2", "26.5"}) {
            assertEquals(BotBackend.MANNEQUIN,
                    BotBackendSelector.decide(BotBackend.AUTO, version, false,
                            "ServerPlayer backend unavailable on " + version).backend());
        }
    }

    @Test
    void explicitServerPlayerIneligibleFallsBackWithTheGateReason() {
        var decision = BotBackendSelector.decide(BotBackend.SERVERPLAYER, "26.3", false,
                "ServerPlayer backend unavailable on 26.3: missing handle 'ServerPlayer#ctor'");
        assertEquals(BotBackend.MANNEQUIN, decision.backend());
        assertTrue(decision.reason().contains("missing handle 'ServerPlayer#ctor'"));
    }

    @Test
    void mannequinRequestedAlwaysWins() {
        assertEquals(BotBackend.MANNEQUIN,
                BotBackendSelector.decide(BotBackend.MANNEQUIN, "26.3", true, "ok").backend());
    }
}
