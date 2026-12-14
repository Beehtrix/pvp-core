package org.pvpcore.config.managed;

import org.spongepowered.configurate.ConfigurationNode;

/**
 * Turns a validated node tree into a typed value. Implementations must be total: a bad
 * value produces a diagnostic and the default, never an exception. Defaults live here
 * and nowhere else.
 */
@FunctionalInterface
public interface ConfigCodec<T> {
    T decode(ConfigurationNode root, ConfigDiagnostics diagnostics);
}
