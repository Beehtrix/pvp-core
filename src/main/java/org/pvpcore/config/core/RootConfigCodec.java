package org.pvpcore.config.core;

import org.pvpcore.config.managed.ConfigCodec;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigValues;
import org.pvpcore.config.managed.ManagedConfig;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Decodes the root config.yml. Version 1; no migrations yet.
 *
 * <p>Mechanic toggles are decoded as a plain map. A corrupt toggle is dropped with a warning,
 * so {@code CoreConfig.isEnabled(id, defaultEnabled())} resolves it to the mechanic's own
 * default. Mechanic-specific settings stay with their mechanics (step 6 moves them).</p>
 */
public final class RootConfigCodec implements ConfigCodec<RootConfig> {

    public static final String RELATIVE_PATH = "config.yml";
    public static final int CURRENT_VERSION = 1;

    /** The only handle to the root config.yml. Everything else goes through this. */
    public static final ManagedConfig<RootConfig> MANAGED = new ManagedConfig<>(
            "root", RELATIVE_PATH, CURRENT_VERSION, List.of(), new RootConfigCodec());

    @Override
    public RootConfig decode(ConfigurationNode root, ConfigDiagnostics d) {
        return new RootConfig(
                ConfigValues.bool(root, "debug", false, d),
                // Missing key falls back to false: the code and the bundled template both default off.
                ConfigValues.bool(root, "command-bridge.enabled", false, d),
                mechanicToggles(root, d),
                entities(root, "legacyprojectiles", d),
                entities(root, "nospread", d));
    }

    private static Map<String, Boolean> mechanicToggles(ConfigurationNode root, ConfigDiagnostics d) {
        Map<String, Boolean> toggles = new LinkedHashMap<>();
        for (Map.Entry<Object, ? extends ConfigurationNode> entry
                : root.node("mechanics").childrenMap().entrySet()) {
            String id = String.valueOf(entry.getKey());
            String path = "mechanics." + id + ".enabled";
            Object raw = ConfigValues.raw(root, path);
            if (raw == null) {
                continue;
            }
            if (raw instanceof Boolean value) {
                toggles.put(id, value);
            } else {
                d.warn(path, "must be true or false, got " + raw + "; using the mechanic default");
            }
        }
        return toggles;
    }

    /** Absent stays absent; an explicit empty list stays an empty list. */
    private static Optional<List<String>> entities(ConfigurationNode root, String id, ConfigDiagnostics d) {
        String path = "mechanics." + id + ".entities";
        Object raw = ConfigValues.raw(root, path);
        if (raw == null) {
            return Optional.empty();
        }
        if (!(raw instanceof List<?> list)) {
            d.warn(path, "must be a list of entity names, got " + raw + "; using the mechanic default");
            return Optional.empty();
        }
        List<String> names = new ArrayList<>(list.size());
        for (Object item : list) {
            names.add(String.valueOf(item));
        }
        return Optional.of(names);
    }
}
