package org.pvpcore.features.worldgen;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Server-free checks for config warning prefixes and tier-height bounds. */
class WorldGenSettingsConfigWarningsTest {

    private static final long SEED = 12345L;

    private static WorldGenConfigCodec.Loaded decode(YamlConfiguration cfg, ConfigDiagnostics d)
            throws IOException {
        return new WorldGenConfigCodec().decode(ConfigDocumentIO.parseText(cfg.saveToString()), d);
    }

    /** Warnings for biome keys must name the full dotted key path. */
    @Test
    void warningPrefixUsesBiomesRoot() throws IOException {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("biomes.desert.surface-y", 20);
        ConfigDiagnostics d = new ConfigDiagnostics();

        decode(cfg, d);

        assertTrue(d.warnings().stream().anyMatch(w -> w.startsWith("biomes.desert surface-y=20")),
                () -> "expected biomes.desert prefix, got " + d.warnings());
    }

    /** A tier-height below 4 is warned about and used as 4, matching both terrain profiles. */
    @Test
    void tierHeightBelowFourWarnsAndMatchesExplicitFour() throws IOException {
        YamlConfiguration low = new YamlConfiguration();
        for (ArenaBiome biome : ArenaBiome.values()) {
            low.set("biomes." + biome.configPath() + ".tier-height", 2);
        }
        ConfigDiagnostics d = new ConfigDiagnostics();
        WorldGenSettings settings = new WorldGenSettings();
        settings.apply(decode(low, d).snapshot());

        assertTrue(d.warnings().stream().anyMatch(w -> w.startsWith("biomes.plains tier-height=")
                        && w.contains("is below 4")),
                () -> "expected a below-4 warning for plains, got " + d.warnings());
        assertEquals(4.0, settings.terrainFor(ArenaBiome.PLAINS).tierHeight());
        assertEquals(4.0, settings.terrainFor(ArenaBiome.DESERT).tierHeight());

        YamlConfiguration floor = new YamlConfiguration();
        for (ArenaBiome biome : ArenaBiome.values()) {
            floor.set("biomes." + biome.configPath() + ".tier-height", 4);
        }
        WorldGenSettings reference = new WorldGenSettings();
        reference.apply(decode(floor, new ConfigDiagnostics()).snapshot());

        for (ArenaBiome biome : ArenaBiome.values()) {
            for (int x = -64; x <= 64; x += 8) {
                int expected = WorldGenSettings.surfaceAt(reference.snapshot(), biome, SEED, x, x / 2, -64, 320);
                int actual = WorldGenSettings.surfaceAt(settings.snapshot(), biome, SEED, x, x / 2, -64, 320);
                assertEquals(expected, actual, biome + " surface differs at x=" + x);
            }
        }
    }
}
