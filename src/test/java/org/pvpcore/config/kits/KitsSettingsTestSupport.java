package org.pvpcore.config.kits;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigDocumentIO;

/**
 * Builds the typed kits settings the runtime would get for a YAML test config, through the
 * same codec (so validators run exactly as in production).
 */
public final class KitsSettingsTestSupport {

    private KitsSettingsTestSupport() {
    }

    public static KitsSettings of(FileConfiguration config) {
        try {
            String text = config.saveToString();
            return new KitsConfigCodec().decode(
                    text.isBlank() ? ConfigDocumentIO.parseText("{}") : ConfigDocumentIO.parseText(text),
                    new ConfigDiagnostics());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public static KitsSettings of(String yaml) {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException(e);
        }
        return of(config);
    }

    public static KitsSettings empty() {
        return of(new YamlConfiguration());
    }
}
