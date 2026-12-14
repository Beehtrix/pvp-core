package org.pvpcore.features.combat;

import org.pvpcore.config.managed.ConfigCodec;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigValues;
import org.pvpcore.config.managed.ManagedConfig;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.List;

/** Maps combat/config.yml onto {@link CombatConfig}. Version 1; no migrations yet. */
public final class CombatConfigCodec implements ConfigCodec<CombatConfig> {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    /** The only handle to combat/config.yml. Everything else goes through this. */
    public static final ManagedConfig<CombatConfig> MANAGED = new ManagedConfig<>(
            "combat", CombatConfig.RELATIVE_PATH, 1, List.of(), new CombatConfigCodec());

    @Override
    public CombatConfig decode(ConfigurationNode root, ConfigDiagnostics d) {
        return new CombatConfig(
                ConfigValues.bool(root, "enabled", false, d),
                ConfigValues.boundedLong(root, "tag-duration-seconds",
                        CombatConfig.DEFAULT_TAG_DURATION_SECONDS, CombatConfig.MAX_TAG_DURATION_SECONDS, d)
                        * NANOS_PER_SECOND,
                ConfigValues.boundedLong(root, "anchor-attribution-window-seconds",
                        CombatConfig.DEFAULT_ANCHOR_WINDOW_SECONDS, CombatConfig.MAX_ANCHOR_WINDOW_SECONDS, d)
                        * NANOS_PER_SECOND,
                ConfigValues.boundedDouble(root, "anchor-attribution-radius-blocks",
                        CombatConfig.DEFAULT_ANCHOR_RADIUS_BLOCKS, CombatConfig.MAX_ANCHOR_RADIUS_BLOCKS, d),
                ConfigValues.enumValue(root, "penalty.mode", PenaltyMode.class,
                        CombatConfig.DEFAULT_PENALTY_MODE, d),
                ConfigValues.bool(root, "triggers.explosions", CombatConfig.DEFAULT_TRIGGER_EXPLOSIONS, d),
                ConfigValues.bool(root, "triggers.ender-pearl", CombatConfig.DEFAULT_TRIGGER_ENDER_PEARL, d),
                ConfigValues.bool(root, "triggers.combat-zone", CombatConfig.DEFAULT_TRIGGER_COMBAT_ZONE, d),
                ConfigValues.boundedDouble(root, "triggers.combat-zone-radius",
                        CombatConfig.DEFAULT_COMBAT_ZONE_RADIUS_BLOCKS, CombatConfig.MAX_COMBAT_ZONE_RADIUS_BLOCKS, d),
                ConfigValues.bool(root, "safe-zone-move-blocking", CombatConfig.DEFAULT_SAFE_ZONE_MOVE_BLOCKING, d),
                ConfigValues.bool(root, "enforcement.action-bar", CombatConfig.DEFAULT_ENFORCEMENT_ACTION_BAR, d),
                ConfigValues.bool(root, "enforcement.block-teleports",
                        CombatConfig.DEFAULT_ENFORCEMENT_BLOCK_TELEPORTS, d),
                ConfigValues.bool(root, "enforcement.block-kit-actions",
                        CombatConfig.DEFAULT_ENFORCEMENT_BLOCK_KIT_ACTIONS, d));
    }
}
