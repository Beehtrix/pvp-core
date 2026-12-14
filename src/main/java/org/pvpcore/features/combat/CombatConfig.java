package org.pvpcore.features.combat;

/**
 * Typed, validated combat settings. Built by {@link CombatConfigCodec}; this record holds no parsing logic.
 * Times are stored in nanoseconds for the combat clock.
 */
public record CombatConfig(
        boolean enabled,
        long tagDurationNanos,
        long anchorAttributionWindowNanos,
        double anchorAttributionRadiusBlocks,
        PenaltyMode penaltyMode,
        boolean triggerExplosions,
        boolean triggerEnderPearl,
        boolean triggerCombatZone,
        double combatZoneRadiusBlocks,
        boolean safeZoneMoveBlocking,
        boolean enforcementActionBar,
        boolean enforcementBlockTeleports,
        boolean enforcementBlockKitActions) {

    /** Backwards-compatible constructor: enforcement defaults to fully on. */
    public CombatConfig(
            boolean enabled,
            long tagDurationNanos,
            long anchorAttributionWindowNanos,
            double anchorAttributionRadiusBlocks,
            PenaltyMode penaltyMode,
            boolean triggerExplosions,
            boolean triggerEnderPearl,
            boolean triggerCombatZone,
            double combatZoneRadiusBlocks,
            boolean safeZoneMoveBlocking) {
        this(enabled, tagDurationNanos, anchorAttributionWindowNanos, anchorAttributionRadiusBlocks,
                penaltyMode, triggerExplosions, triggerEnderPearl, triggerCombatZone,
                combatZoneRadiusBlocks, safeZoneMoveBlocking, true, true, true);
    }

    /** Path of the config file relative to the plugin data folder. */
    public static final String RELATIVE_PATH = "combat/config.yml";

    public static final long DEFAULT_TAG_DURATION_SECONDS = 15L;
    public static final long DEFAULT_ANCHOR_WINDOW_SECONDS = 3L;
    public static final double DEFAULT_ANCHOR_RADIUS_BLOCKS = 2.0D;

    /**
     * Changed from NONE to DROP (B19). Matches the shipped template and the README. A missing key is
     * written into the file as "drop" on first load, so the behaviour is visible in the file.
     */
    public static final PenaltyMode DEFAULT_PENALTY_MODE = PenaltyMode.DROP;
    public static final boolean DEFAULT_TRIGGER_EXPLOSIONS = true;
    public static final boolean DEFAULT_TRIGGER_ENDER_PEARL = true;
    public static final boolean DEFAULT_TRIGGER_COMBAT_ZONE = false;
    public static final double DEFAULT_COMBAT_ZONE_RADIUS_BLOCKS = 10.0D;
    public static final boolean DEFAULT_SAFE_ZONE_MOVE_BLOCKING = true;
    public static final boolean DEFAULT_ENFORCEMENT_ACTION_BAR = true;
    public static final boolean DEFAULT_ENFORCEMENT_BLOCK_TELEPORTS = true;
    public static final boolean DEFAULT_ENFORCEMENT_BLOCK_KIT_ACTIONS = true;

    public static final long MAX_TAG_DURATION_SECONDS = 3600L;
    public static final long MAX_ANCHOR_WINDOW_SECONDS = 60L;
    public static final double MAX_ANCHOR_RADIUS_BLOCKS = 10.0D;
    public static final double MAX_COMBAT_ZONE_RADIUS_BLOCKS = 64.0D;

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    /** Seconds for log lines, derived from the validated nanoseconds. */
    public long tagDurationSeconds() {
        return tagDurationNanos / NANOS_PER_SECOND;
    }

    /** Seconds for log lines, derived from the validated nanoseconds. */
    public long anchorAttributionWindowSeconds() {
        return anchorAttributionWindowNanos / NANOS_PER_SECOND;
    }
}
