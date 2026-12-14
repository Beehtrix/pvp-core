package org.pvpcore.config.managed;

import org.bukkit.plugin.java.JavaPlugin;
import org.pvpcore.config.store.SafeYaml;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * File access for the managed layer. Reads go through Configurate. Writes receive finished
 * text from {@link CommentPreservingWriter}; this class only makes the replacement safe.
 * Rule: a file that cannot be read is never written.
 */
public final class ConfigDocumentIO {

    /** The file exists but could not be read or parsed. */
    public static final class CorruptFileException extends IOException {
        public CorruptFileException(Path file, Throwable cause) {
            super("not readable as YAML, left untouched: " + file.getFileName()
                    + " (" + cause.getMessage() + ")", cause);
        }
    }

    private ConfigDocumentIO() {
    }

    private static YamlConfigurationLoader loader(Path path) {
        return YamlConfigurationLoader.builder()
                .path(path)
                .nodeStyle(NodeStyle.BLOCK)
                .indent(2)
                .build();
    }

    /** Strict read of an existing file. Any failure throws {@link CorruptFileException}. */
    public static ConfigurationNode read(Path file) throws IOException {
        try {
            return loader(file).load();
        } catch (Exception e) {
            throw new CorruptFileException(file, e);
        }
    }

    /**
     * Parses YAML text in memory. Used for the user's file, the bundled template, and the
     * verify-before-write check.
     */
    public static ConfigurationNode parseText(String text) throws IOException {
        try {
            return YamlConfigurationLoader.builder()
                    .nodeStyle(NodeStyle.BLOCK)
                    .indent(2)
                    .buildAndLoadString(text);
        } catch (Exception e) {
            throw new IOException("not readable as YAML (" + e.getMessage() + ")", e);
        }
    }

    /** An empty node tree, used for defaults-only decoding. Touches no disk. */
    public static ConfigurationNode emptyNode() {
        try {
            return loader(Path.of("unused.yml")).createNode();
        } catch (Exception e) {
            throw new IllegalStateException("could not create an empty config node", e);
        }
    }

    /** Raw text of a bundled jar resource. */
    public static String readBundledText(JavaPlugin plugin, String relativePath) throws IOException {
        try (InputStream in = plugin.getResource(relativePath)) {
            if (in == null) {
                throw new IOException("bundled resource missing: " + relativePath);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Adds every leaf present in {@code defaults} but absent from {@code target}.
     * Existing values are never changed. Returns true when anything was added.
     */
    public static boolean mergeMissing(ConfigurationNode target, ConfigurationNode defaults) {
        boolean changed = false;
        for (Map.Entry<Object, ? extends ConfigurationNode> entry : defaults.childrenMap().entrySet()) {
            ConfigurationNode defaultChild = entry.getValue();
            ConfigurationNode mine = target.node(entry.getKey());
            if (defaultChild.isMap()) {
                if (defaultChild.childrenMap().isEmpty()) {
                    // An empty map default (e.g. "rules: {}") has no children to recurse into,
                    // so it must be materialised explicitly or it never reaches the file.
                    if (mine.virtual()) {
                        setValue(mine, Map.of());
                        changed = true;
                    }
                } else {
                    changed |= mergeMissing(mine, defaultChild);
                }
            } else if (mine.virtual()) {
                setValue(mine, defaultChild.raw());
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Replaces {@code file} with {@code text}. The text is parsed back before anything changes
     * on disk. The current file is backed up first, then the replacement is moved into place
     * atomically. Any failure before the move leaves the original file untouched.
     */
    public static void writeAtomically(Path file, String text) throws IOException {
        parseText(text);
        Path dir = file.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        if (Files.exists(file)) {
            SafeYaml.backup(file);
        }
        Path tmp = Files.createTempFile(dir, file.getFileName() + ".", ".tmp");
        try {
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            moveAtomically(tmp, file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static void setValue(ConfigurationNode node, Object value) {
        try {
            node.set(value);
        } catch (Exception e) {
            throw new IllegalStateException("could not set a config value", e);
        }
    }

    /** Sets a value at a dotted path, creating intermediate maps. Checked exceptions are wrapped. */
    public static void put(ConfigurationNode root, String dottedPath, Object value) {
        setValue(root.node((Object[]) dottedPath.split("\\.")), value);
    }

    /** Renders a node tree back to YAML text, in memory. */
    public static String toText(ConfigurationNode root) throws IOException {
        try {
            return YamlConfigurationLoader.builder()
                    .nodeStyle(NodeStyle.BLOCK)
                    .indent(2)
                    .buildAndSaveString(root);
        } catch (Exception e) {
            throw new IOException("could not render the config tree", e);
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
