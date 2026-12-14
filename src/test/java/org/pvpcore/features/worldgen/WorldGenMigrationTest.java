package org.pvpcore.features.worldgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.*;

class WorldGenMigrationTest {

    @TempDir Path dir;

    private static String template() throws IOException {
        try (InputStream in = WorldGenMigrationTest.class.getResourceAsStream("/worldgen/config.yml")) {
            assertNotNull(in, "worldgen/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private WorldGenConfigCodec.Loaded load(String content) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, content);
        return WorldGenConfigCodec.MANAGED.loadFrom(file, template()).value();
    }

    private ConfigurationNode saved() throws IOException {
        return ConfigDocumentIO.parseText(Files.readString(dir.resolve("config.yml")));
    }

    private static List<String> captureLogs(Executable action) throws Throwable {
        List<String> messages = new ArrayList<>();
        Handler handler = new Handler() {
            @Override public void publish(LogRecord record) { messages.add(record.getMessage()); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        WorldGenConfigCodec.LOG.addHandler(handler);
        try {
            action.execute();
        } finally {
            WorldGenConfigCodec.LOG.removeHandler(handler);
        }
        return messages;
    }

    @Test
    void legacyDesertKeysMoveUnderBiomes() throws IOException {
        WorldGenConfigCodec.Loaded loaded = load("surface-y: 70\n");

        assertEquals(70, loaded.snapshot().terrain().get(ArenaBiome.DESERT).surfaceY());
        ConfigurationNode after = saved();
        assertTrue(after.node("surface-y").virtual(), "root key must be gone");
        assertEquals(2, after.node("config-version").getInt());
    }

    @Test
    void desertKeysIgnoredWhenBiomesDesertExists() throws Throwable {
        List<String> logs = captureLogs(() -> {
            WorldGenConfigCodec.Loaded loaded = load(
                    "biomes:\n  desert:\n    surface-y: 50\nsurface-y: 70\n");
            assertEquals(50, loaded.snapshot().terrain().get(ArenaBiome.DESERT).surfaceY(),
                    "existing biomes.desert value must win");
            assertTrue(saved().node("surface-y").virtual(), "ignored root key must be removed");
        });
        assertTrue(logs.stream().anyMatch(m -> m.contains("ignored because biomes.desert")),
                logs.toString());
    }

    @Test
    void disableDayCycleInverts() throws IOException {
        assertFalse(load("disable-day-cycle: true\n").snapshot().allowDayCycle());
        assertTrue(load("disable-day-cycle: false\n").snapshot().allowDayCycle());
    }

    @Test
    void canonicalDayCycleKeyWins() throws IOException {
        WorldGenConfigCodec.Loaded loaded = load("allow-day-cycle: true\nallow-daylight-cycle: false\n");

        assertTrue(loaded.snapshot().allowDayCycle());
        assertTrue(saved().node("allow-daylight-cycle").virtual(), "alias must be dropped");
    }

    @Test
    void timeAliasMapsToDayTime() throws IOException {
        WorldGenConfigCodec.Loaded loaded = load("time: 12000\n");

        assertEquals(12000L, loaded.snapshot().dayTime());
        assertTrue(saved().node("time").virtual(), "alias must be dropped");
    }
}
