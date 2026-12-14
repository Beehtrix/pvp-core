package org.pvpcore.config.store;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

/**
 * The only sanctioned way to write a PvPCore YAML file in step 1.
 * Refuses to touch a file it cannot parse, verifies the rendered text before it
 * reaches disk, keeps a backup, and replaces the target atomically.
 */
public final class SafeYaml {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    private SafeYaml() {
    }

    /** The file exists but is not valid YAML. Callers must not overwrite it. */
    public static final class CorruptFileException extends IOException {
        public CorruptFileException(Path file, Throwable cause) {
            super("Config file is not valid YAML and was left untouched: " + file, cause);
        }
    }

    /** Missing file returns an empty config. A corrupt file throws, and never returns empty. */
    public static YamlConfiguration readStrict(Path file) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        if (!Files.exists(file)) {
            return yaml;
        }
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
            return yaml;
        } catch (InvalidConfigurationException e) {
            throw new CorruptFileException(file, e);
        }
    }

    /** Parses rendered text back. Throws before anything is written. */
    public static void verify(String text) throws IOException {
        try {
            new YamlConfiguration().loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IOException("Refusing to write invalid YAML", e);
        }
    }

    /** Copies the current file to {@code <name>.bak-<utc-stamp>} and returns the backup path. */
    public static Path backup(Path file) throws IOException {
        String base = file.getFileName() + ".bak-" + STAMP.format(Instant.now());
        Path target = file.resolveSibling(base);
        // Millisecond stamps can collide when several writes happen at once; never overwrite a backup.
        for (int suffix = 1; Files.exists(target); suffix++) {
            target = file.resolveSibling(base + "-" + suffix);
        }
        Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /** Writes text to a temp file in the same directory, then replaces the target atomically. */
    public static void replaceAtomically(Path file, String text) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, file.getFileName() + ".", ".tmp");
        try {
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Single-file convenience: strict read, edit, verify, backup, atomic replace. */
    public static void update(Path file, Consumer<YamlConfiguration> edit) throws IOException {
        new YamlTransaction().edit(file, edit).commit();
    }
}
