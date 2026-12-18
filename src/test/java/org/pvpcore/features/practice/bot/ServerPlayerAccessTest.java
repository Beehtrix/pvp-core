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
import static org.junit.jupiter.api.Assertions.assertThrows;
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
    void requiredAndOptionalClassificationsAreExplicitAndDisjoint() {
        List<String> required = ServerPlayerAccess.requiredHandleNames();
        List<String> optional = ServerPlayerAccess.optionalHandleNames();
        Set<String> found = new HashSet<>(required);

        assertTrue(ServerPlayerAccess.missingHandles(found, required).isEmpty());
        assertTrue(required.stream().noneMatch(optional::contains),
                "required and optional handle rows must be disjoint");
        // Controller ruling: equipment detection is REQUIRED, not optional. Simulate the only
        // missing handle through the same pure machinery resolve() uses.
        assertTrue(required.contains("LivingEntity#detectEquipmentUpdates"));
        assertTrue(found.remove("LivingEntity#detectEquipmentUpdates"));
        assertEquals(List.of("LivingEntity#detectEquipmentUpdates"),
                ServerPlayerAccess.missingHandles(found, required));
        // Controller ruling: the connection flow must be the vanilla server-side SERVERBOUND.
        assertTrue(required.contains("PacketFlow#SERVERBOUND"));
        assertFalse(required.contains("PacketFlow#CLIENTBOUND"));
    }

    @Test
    void canonicalWrapperIsTheOnlyWrapperSurface() {
        assertTrue(ServerPlayerAccess.requiredHandleNames().contains("Entity#getBukkitEntity"));
        assertThrows(NoSuchMethodException.class,
                () -> ServerPlayerAccess.class.getMethod("newCraftPlayer", Object.class, Object.class));
    }
}
