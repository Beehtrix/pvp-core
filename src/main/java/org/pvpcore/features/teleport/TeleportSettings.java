package org.pvpcore.features.teleport;

/** Typed, clamped view of teleportation/config.yml. Immutable, so reads never race a reload. */
public record TeleportSettings(
        boolean enabled,
        int requestExpirySeconds,
        int requestCooldownSeconds,
        int warmupSeconds,
        boolean cancelWarmupOnMove,
        int cooldownSeconds,
        boolean respectBedAndAnchor) {
}