package org.pvpcore.config.managed;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ManagedConfigTest {

    record Value(String name) {
    }

    private static final String TEMPLATE_V2 = "config-version: 2\nname: default\n";

    private static final ConfigMigration.Step RENAME_OLD_TO_NAME = root -> {
        Object old = root.node("old").raw();
        if (old != null) {
            root.node("name").set(old);
        }
        root.node("old").set(null);
    };

    private static ManagedConfig<Value> managed(ConfigMigration.Step step) {
        return new ManagedConfig<>("test", "test.yml", 2,
                List.of(new ConfigMigration(1, step)),
                (root, d) -> {
                    Object raw = root.node("name").raw();
                    return new Value(raw == null ? "default" : String.valueOf(raw));
                });
    }

    private static long backups(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().contains(".bak-")).count();
        }
    }

    @Test
    void migratesOldVersionAndBacksUpOriginal(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("c.yml");
        Files.writeString(file, "config-version: 1\nold: x\n");

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(ManagedConfig.Status.MIGRATED, loaded.status());
        assertEquals("x", loaded.value().name());
        String after = Files.readString(file);
        assertTrue(after.contains("config-version: 2"), after);
        assertTrue(after.contains("name: x"), after);
        assertEquals(1, backups(dir));
    }

    @Test
    void missingVersionKeyIsTreatedAsVersionOne(@TempDir Path dir) throws IOException {
        // Regression: reading the version after merging defaults would stamp it as 2 and skip the migration.
        Path file = dir.resolve("c.yml");
        Files.writeString(file, "old: x\n");

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(ManagedConfig.Status.MIGRATED, loaded.status());
        assertEquals("x", loaded.value().name());
    }

    @Test
    void newerVersionIsReadAndNeverWritten(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("c.yml");
        String text = "config-version: 9\nname: future\n";
        Files.writeString(file, text);

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(ManagedConfig.Status.NEWER_VERSION, loaded.status());
        assertTrue(loaded.keepPrevious(), "a downgrade must not silently adopt newer-schema values");
        assertEquals(text, Files.readString(file));
        assertEquals(0, backups(dir));
    }

    @Test
    void corruptFileIsKeptAndDefaultsUsed(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("c.yml");
        String broken = "name: [unclosed\n";
        Files.writeString(file, broken);

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(ManagedConfig.Status.CORRUPT, loaded.status());
        assertTrue(loaded.keepPrevious());
        assertEquals("default", loaded.value().name());
        assertEquals(broken, Files.readString(file));
    }

    @Test
    void failedMigrationIsKeptAndNotWritten(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("c.yml");
        String text = "config-version: 1\nold: x\n";
        Files.writeString(file, text);
        ConfigMigration.Step failing = root -> {
            throw new IllegalStateException("boom");
        };

        var loaded = managed(failing).loadFrom(file, TEMPLATE_V2);

        assertEquals(ManagedConfig.Status.MIGRATION_FAILED, loaded.status());
        assertTrue(loaded.keepPrevious());
        assertEquals(text, Files.readString(file));
    }

    @Test
    void unpatchableFileKeepsOriginalAndWarns(@TempDir Path dir) throws IOException {
        // The migration needs to rewrite a value the patcher refuses (a block scalar). The file
        // must survive untouched, and the load must still return the migrated values for this run.
        Path file = dir.resolve("c.yml");
        String text = "config-version: 1\nold: |\n  multi\n  line\n";
        Files.writeString(file, text);

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(text, Files.readString(file));
        assertTrue(loaded.warnings().stream().anyMatch(w -> w.contains("could not be saved")),
                loaded.warnings().toString());
        assertEquals(0, backups(dir));
    }

    @Test
    void invalidVersionValueIsNotWrittenOrMigrated(@TempDir Path dir) throws IOException {
        // Only a missing key means version 1. A quoted "1" must not trigger migrations or a rewrite.
        Path file = dir.resolve("c.yml");
        String text = "config-version: \"1\"\nold: x\n";
        Files.writeString(file, text);

        var loaded = managed(RENAME_OLD_TO_NAME).loadFrom(file, TEMPLATE_V2);

        assertEquals(text, Files.readString(file));
        assertEquals(0, backups(dir));
        assertTrue(loaded.warnings().stream().anyMatch(w -> w.contains("config-version")));
    }

    @Test
    void constructorRejectsGapInMigrations() {
        assertThrows(IllegalArgumentException.class,
                () -> new ManagedConfig<>("test", "test.yml", 3,
                        List.of(new ConfigMigration(1, root -> { })),
                        (root, d) -> new Value("x")));
    }
}
