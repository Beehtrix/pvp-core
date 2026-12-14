package org.pvpcore.config.managed;

import org.spongepowered.configurate.ConfigurationNode;

/**
 * One upgrade step. {@code from} is the version this step upgrades from; the result is
 * {@code from + 1}. Steps run in order on the user's own keys, before defaults are merged.
 */
public record ConfigMigration(int from, Step step) {

    @FunctionalInterface
    public interface Step {
        void apply(ConfigurationNode root) throws Exception;
    }
}
