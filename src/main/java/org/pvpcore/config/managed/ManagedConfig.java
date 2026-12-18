package org.pvpcore.config.managed;

import org.bukkit.plugin.java.JavaPlugin;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * One managed YAML file: location, schema version, migrations and typed codec.
 *
 * Load policy:
 * - Missing file: copied from the bundled template, then loaded.
 * - Unreadable file: never written. Defaults are returned with status CORRUPT, and the
 *   caller keeps its previous values on reload.
 * - Newer version than this build: decoded for enable-time defaults and a warning, never
 *   written; on reload the previous settings are kept.
 * - Older version: migrated on the user's own keys. The file is rewritten only when the
 *   patch succeeds; a refused patch keeps the original and warns.
 * - Missing keys: filled from the bundled template, with the template's comments.
 */
public final class ManagedConfig<T> {

    public static final String VERSION_KEY = "config-version";

    public enum Status { OK, MIGRATED, NEWER_VERSION, CORRUPT, MIGRATION_FAILED }

    public record Loaded<V>(V value, Status status, List<String> warnings, Path file) {

        /** True when the caller should keep what it already had. */
        public boolean keepPrevious() {
            // A newer schema may define keys this build reads differently, so adopting its
            // values after a downgrade must not happen silently either.
            return status == Status.CORRUPT || status == Status.MIGRATION_FAILED
                    || status == Status.NEWER_VERSION;
        }

        public void report(Logger logger, String id) {
            for (String warning : warnings) {
                logger.warning(id + ": " + warning);
            }
        }
    }

    private final String id;
    private final String relativePath;
    private final int currentVersion;
    private final Map<Integer, ConfigMigration> migrations = new HashMap<>();
    private final ConfigCodec<T> codec;
    private volatile Status lastStatus;

    public ManagedConfig(String id, String relativePath, int currentVersion,
                         List<ConfigMigration> steps, ConfigCodec<T> codec) {
        if (currentVersion < 1) {
            throw new IllegalArgumentException(id + ": currentVersion must be >= 1");
        }
        for (ConfigMigration step : steps) {
            if (step.from() < 1 || step.from() >= currentVersion) {
                throw new IllegalArgumentException(id + ": migration from " + step.from()
                        + " is outside 1.." + (currentVersion - 1));
            }
            if (migrations.put(step.from(), step) != null) {
                throw new IllegalArgumentException(id + ": duplicate migration from " + step.from());
            }
        }
        for (int version = 1; version < currentVersion; version++) {
            if (!migrations.containsKey(version)) {
                throw new IllegalArgumentException(id + ": no migration from version " + version);
            }
        }
        this.id = id;
        this.relativePath = relativePath;
        this.currentVersion = currentVersion;
        this.codec = codec;
    }

    public String id() {
        return id;
    }

    public Status lastStatus() {
        return lastStatus;
    }

    /** Resolves the file under the plugin data folder, creating it from the bundle if absent. */
    public Loaded<T> load(JavaPlugin plugin) {
        Path file = plugin.getDataFolder().toPath().resolve(relativePath);
        try {
            if (!Files.exists(file)) {
                plugin.saveResource(relativePath, false);
            }
            return loadFrom(file, ConfigDocumentIO.readBundledText(plugin, relativePath));
        } catch (IOException | RuntimeException e) {
            ConfigDiagnostics diag = new ConfigDiagnostics();
            diag.warn(relativePath, "could not be loaded and was left untouched; using defaults. "
                    + e.getMessage());
            return publish(file, codec.decode(ConfigDocumentIO.emptyNode(), diag), Status.CORRUPT, diag);
        }
    }

    /** Loads an existing file against its bundled template. Used by {@link #load} and by tests. */
    public Loaded<T> loadFrom(Path file, String templateText) {
        ConfigDiagnostics diag = new ConfigDiagnostics();
        String name = file.getFileName().toString();

        String originalText;
        ConfigurationNode stored;
        try {
            originalText = Files.readString(file, StandardCharsets.UTF_8);
            stored = ConfigDocumentIO.parseText(originalText);
        } catch (IOException | RuntimeException e) {
            diag.warn(name, "is not valid YAML and was left untouched; using defaults. " + e.getMessage());
            return publish(file, codec.decode(ConfigDocumentIO.emptyNode(), diag), Status.CORRUPT, diag);
        }

        ConfigurationNode defaults;
        try {
            defaults = ConfigDocumentIO.parseText(templateText);
        } catch (IOException | RuntimeException e) {
            diag.warn(name, "bundled defaults are invalid; the file was not changed. " + e.getMessage());
            return publish(file, codec.decode(stored, diag), Status.OK, diag);
        }

        // An invalid version value refuses the write: only a missing key means version 1.
        Object versionRaw = stored.node(VERSION_KEY).raw();
        if (versionRaw != null && !(versionRaw instanceof Number number
                && number.doubleValue() == Math.rint(number.doubleValue()) && number.longValue() >= 1)) {
            diag.warn(VERSION_KEY, "must be a whole number >= 1, got " + versionRaw
                    + "; reading as-is and not saving");
            ConfigDocumentIO.mergeMissing(stored, defaults);
            return publish(file, codec.decode(stored, diag), Status.OK, diag);
        }

        // The version is read from the user's own tree, before any defaults are merged in.
        int version = storedVersion(stored, diag);
        boolean versionKeyMissing = stored.node(VERSION_KEY).virtual();
        ConfigurationNode working = stored.copy();

        if (version > currentVersion) {
            diag.warn(VERSION_KEY, "is " + version + " but this build understands " + currentVersion
                    + "; reading as-is and not saving");
            ConfigDocumentIO.mergeMissing(working, defaults);
            return publish(file, codec.decode(working, diag), Status.NEWER_VERSION, diag);
        }

        try {
            for (int from = Math.max(1, version); from < currentVersion; from++) {
                migrations.get(from).step().apply(working);
            }
        } catch (Exception e) {
            diag.warn(name, "could not be migrated from version " + version
                    + " and was left untouched; using the saved values where possible. " + e);
            return publish(file, codec.decode(stored, diag), Status.MIGRATION_FAILED, diag);
        }

        boolean migrated = version < currentVersion;
        boolean added = ConfigDocumentIO.mergeMissing(working, defaults);
        ConfigDocumentIO.setValue(working.node(VERSION_KEY), currentVersion);
        boolean changed = migrated || added || versionKeyMissing;

        // Decode before writing: a codec that rejects the migrated values (the kits validators
        // throw) must leave the file untouched.
        T value = codec.decode(working, diag);
        if (changed) {
            try {
                String patched = CommentPreservingWriter.patch(originalText, stored, working, templateText);
                ConfigDocumentIO.writeAtomically(file, patched);
            } catch (IOException | RuntimeException e) {
                diag.warn(name, "could not be saved, so the file was left as it was. Values apply for "
                        + "this run only. " + e.getMessage());
            }
        }
        return publish(file, value, migrated ? Status.MIGRATED : Status.OK, diag);
    }

    /**
     * Applies a structured edit to YAML text without losing comments. Used when several files
     * are staged in one YamlTransaction. Throws, and writes nothing, when the edit cannot be
     * applied exactly.
     */
    public String patchText(String originalText, Consumer<ConfigurationNode> edit, String templateText)
            throws IOException {
        ConfigurationNode before = ConfigDocumentIO.parseText(originalText);
        ConfigurationNode after = before.copy();
        edit.accept(after);
        return patchText(originalText, before, after, templateText);
    }

    /**
     * The text diff behind {@link #patchText}: applies the difference between two trees to the
     * original text. Exposed for callers that already hold the intended tree.
     */
    public static String patchText(String originalText, ConfigurationNode before,
                                   ConfigurationNode after, String templateText) throws IOException {
        return CommentPreservingWriter.patch(originalText, before, after, templateText);
    }

    private int storedVersion(ConfigurationNode root, ConfigDiagnostics diag) {
        Object raw = root.node(VERSION_KEY).raw();
        if (raw == null) {
            return 1;
        }
        if (raw instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue())
                && number.intValue() >= 1) {
            return number.intValue();
        }
        diag.warn(VERSION_KEY, "must be a whole number >= 1, got " + raw + "; refusing to write");
        return currentVersion;
    }

    private Loaded<T> publish(Path file, T value, Status status, ConfigDiagnostics diag) {
        lastStatus = status;
        return new Loaded<>(value, status, diag.warnings(), file);
    }
}
