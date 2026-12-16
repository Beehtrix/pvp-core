package org.pvpcore.features.practice.bot;

import org.pvpcore.util.VersionSupport;

/**
 * Eligibility gate for the internal ServerPlayer bot backend. It checks the
 * verified server range and then whether every required handle resolves;
 * nothing here loads a bridge class. Detail strings are composed for the
 * selector's reason and never expose a partial backend.
 */
public final class NmsServerPlayerGate {

    public static final String MINECRAFT_MIN = "26.3";
    public static final String MINECRAFT_MAX = "26.4";

    public record Status(boolean eligible, String unavailableDetail) { }

    private NmsServerPlayerGate() {
    }

    public static Status status() {
        String version = VersionSupport.minecraftVersion();
        if (!supportsServer(version)) {
            return new Status(false, "ServerPlayer backend unavailable on " + version
                    + ": outside " + MINECRAFT_MIN + "-" + MINECRAFT_MAX);
        }
        ServerPlayerAccess.Availability availability = ServerPlayerAccess.resolveAvailability();
        if (!availability.handled()) {
            return new Status(false, "ServerPlayer backend unavailable on " + version
                    + ": " + availability.unavailableDetail());
        }
        return new Status(true, "ServerPlayer handles resolved on " + version);
    }

    public static boolean supportsServer(String minecraftVersion) {
        return minecraftVersion != null
                && VersionSupport.compare(minecraftVersion, MINECRAFT_MIN) >= 0
                && VersionSupport.compare(minecraftVersion, MINECRAFT_MAX) <= 0;
    }
}
