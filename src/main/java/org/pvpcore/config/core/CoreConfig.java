package org.pvpcore.config.core;

import org.bukkit.plugin.java.JavaPlugin;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ManagedConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Root config access. Thin delegate over {@link RootConfig}, decoded from config.yml by
 * {@link RootConfigCodec}; the public API is unchanged.
 */
public final class CoreConfig {

    private final JavaPlugin plugin;
    private volatile RootConfig current;

    public CoreConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        this.current = load();
    }

    /**
     * Reads the root {@code debug} flag. Mechanics use it for verbose, per-event logging.
     * Reads the live config, so {@code /pvp-core reload} applies changes.
     */
    public static boolean isDebug(JavaPlugin plugin) {
        if (plugin instanceof PvPCorePlugin pvPCore && pvPCore.coreConfig() != null) {
            return pvPCore.coreConfig().debug();
        }
        return false;
    }

    public boolean debug() {
        return current.debug();
    }

    /** Reads {@code mechanics.<id>.enabled}, falling back to the mechanic's default. */
    public boolean isEnabled(String id, boolean fallback) {
        return current.mechanicToggles().getOrDefault(id, fallback);
    }

    /**
     * Persists {@code mechanics.<id>.enabled} through the comment-preserving managed writer.
     * Returns false when the file cannot be written safely. The in-memory mechanic state is
     * not changed here.
     */
    public boolean setEnabled(String id, boolean enabled) {
        Path file = plugin.getDataFolder().toPath().resolve(RootConfigCodec.RELATIVE_PATH);
        try {
            String original = Files.exists(file) ? Files.readString(file) : "";
            String template = ConfigDocumentIO.readBundledText(plugin, RootConfigCodec.RELATIVE_PATH);
            String patched = RootConfigCodec.MANAGED.patchText(original,
                    node -> ConfigDocumentIO.put(node, "mechanics." + id + ".enabled", enabled), template);
            ConfigDocumentIO.writeAtomically(file, patched);
            plugin.reloadConfig();
            this.current = load();
            return true;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().severe("Could not save mechanic '" + id + "' state: " + e.getMessage());
            return false;
        }
    }

    public void reload() {
        plugin.reloadConfig();
        ManagedConfig.Loaded<RootConfig> loaded = RootConfigCodec.MANAGED.load(plugin);
        loaded.report(plugin.getLogger(), "root");
        if (loaded.keepPrevious()) {
            plugin.getLogger().severe("root: config could not be reloaded; keeping the previous settings.");
            return;
        }
        this.current = loaded.value();
    }

    private RootConfig load() {
        ManagedConfig.Loaded<RootConfig> loaded = RootConfigCodec.MANAGED.load(plugin);
        loaded.report(plugin.getLogger(), "root");
        return loaded.value();
    }
}
