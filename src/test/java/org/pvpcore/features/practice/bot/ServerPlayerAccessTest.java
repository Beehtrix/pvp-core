package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerPlayerAccessTest {

    @Test
    void missingHandlesReturnsTheFirstMissingHandleInTableOrder() {
        List<String> missing = ServerPlayerAccess.missingHandles(
                Set.of("a", "c"), List.of("a", "b", "c", "d"));

        assertEquals("b", missing.get(0));
        assertEquals(List.of("b", "d"), missing);
    }

    @Test
    void missingHandlesIsEmptyWhenEveryRequiredHandleIsFound() {
        assertTrue(ServerPlayerAccess.missingHandles(
                Set.of("a", "b"), List.of("a", "b")).isEmpty());
    }

    @Test
    void resolveAvailabilityFailsClosedUnderMockBukkitNamingTheFirstMissingHandle() {
        MockBukkit.mock();
        try {
            ServerPlayerAccess.Availability availability =
                    assertDoesNotThrow(ServerPlayerAccess::resolveAvailability);

            assertFalse(availability.handled());
            assertNotNull(availability.unavailableDetail());
            assertTrue(availability.unavailableDetail().contains("ServerPlayer#ctor"),
                    () -> "detail must name the first missing handle: " + availability.unavailableDetail());
        } finally {
            MockBukkit.unmock();
        }
    }

    @Test
    void optionalHandlesNeverEnterTheRequiredTable() {
        Set<String> found = new HashSet<>(ServerPlayerAccess.requiredHandleNames());

        assertTrue(ServerPlayerAccess.missingHandles(
                found, ServerPlayerAccess.requiredHandleNames()).isEmpty());
        for (String optional : ServerPlayerAccess.optionalHandleNames()) {
            assertFalse(ServerPlayerAccess.requiredHandleNames().contains(optional),
                    () -> optional + " is optional and must not be required");
        }
    }
}
