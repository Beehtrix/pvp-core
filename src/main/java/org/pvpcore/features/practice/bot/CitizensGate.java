package org.pvpcore.features.practice.bot;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.pvpcore.util.VersionSupport;

/**
 * Runtime Citizens presence/version check with no Citizens types, so it can
 * run before any Citizens bridge class is loaded (gate-before-instantiation).
 *
 * <p>{@link Status#version()} is informational only (logged by the module):
 * the Citizens plugin version (e.g. {@code 2.0.45-b4282}) does not encode the
 * NMS module Citizens loads ({@code v26_3_R1} on 26.3), so it cannot prove
 * server compatibility. Eligibility is decided from the server version in
 * {@link BotBackendSelector#decide}; an old Citizens build that still enables
 * is contained by the linkage-safe spawn fallback in {@code CitizensBotBridge}.
 * The {@link #MINECRAFT_MIN}..{@link #MINECRAFT_MAX} range is intersected with
 * {@link VersionSupport}'s supported range in the selector.
 */
public final class CitizensGate {

    public static final String MINECRAFT_MIN = "26.3";
    public static final String MINECRAFT_MAX = "26.4";

    public record Status(boolean present, boolean enabled, String version) { }

    private CitizensGate() {
    }

    public static Status status() {
        PluginManager plugins = Bukkit.getPluginManager();
        if (plugins == null) {
            return new Status(false, false, null);
        }
        Plugin citizens = plugins.getPlugin("Citizens");
        if (citizens == null) {
            return new Status(false, false, null);
        }
        String version = null;
        try {
            version = citizens.getPluginMeta().getVersion();
        } catch (RuntimeException ignored) {
            // version is informational only; presence/enabled still apply
        }
        return new Status(true, citizens.isEnabled(), version);
    }

    public static boolean supportsServer(String minecraftVersion) {
        return minecraftVersion != null
                && VersionSupport.compare(minecraftVersion, MINECRAFT_MIN) >= 0
                && VersionSupport.compare(minecraftVersion, MINECRAFT_MAX) <= 0;
    }
}
