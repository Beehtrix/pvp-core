package org.pvpcore.config.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Typed view of the root config.yml. Immutable, so reads never race a reload.
 *
 * <p>The entity lists keep the absent-versus-explicit-empty distinction: an empty
 * {@link Optional} means the key is absent (the mechanic's default list applies), while
 * {@code Optional.of(List.of())} means an explicit {@code []} (affect nothing).</p>
 */
public record RootConfig(
        boolean debug,
        boolean commandBridgeEnabled,
        Map<String, Boolean> mechanicToggles,
        Optional<List<String>> legacyProjectilesEntities,
        Optional<List<String>> noSpreadEntities) {

    public RootConfig {
        mechanicToggles = Map.copyOf(mechanicToggles);
        legacyProjectilesEntities = legacyProjectilesEntities.map(List::copyOf);
        noSpreadEntities = noSpreadEntities.map(List::copyOf);
    }
}
