package org.pvpcore.config.kits;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.pvpcore.config.managed.ConfigCodec;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ManagedConfig;
import org.pvpcore.util.kits.LocationFeature;
import org.pvpcore.util.kits.LocationRules;
import org.pvpcore.util.kits.RekitKitResolver;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.Map;

/**
 * Managed schema for kits/config.yml (version 4). Not wired into the runtime in 3e-1: the
 * old KitsConfigLoader still owns the file until 3e-2.
 *
 * <p>Validators keep their old contract: {@link ItemFilterRules}, {@link LocationRules} and
 * {@link RekitKitResolver} throw, which fails the load and keeps the file (their caller turns
 * it into "kits unavailable"), while {@link CustomizeRules} only warns.</p>
 */
public final class KitsConfigCodec implements ConfigCodec<KitsConfigCodec.Loaded> {

    public static final String RELATIVE_PATH = "kits/config.yml";
    public static final int CURRENT_VERSION = KitsConfigMigrations.CURRENT_VERSION;

    /** The only handle to kits/config.yml. Everything else goes through this. */
    public static final ManagedConfig<Loaded> MANAGED = new ManagedConfig<>(
            "kits", RELATIVE_PATH, CURRENT_VERSION, KitsConfigMigrations.all(), new KitsConfigCodec());

    /** The validated rules, unchanged in shape from the old loader. */
    public record Loaded(ItemFilterRules.Settings itemFilter,
                         Map<LocationFeature, LocationRules.Rule> locations,
                         CustomizeRules customize) {
    }

    @Override
    public Loaded decode(ConfigurationNode root, ConfigDiagnostics d) {
        ConfigurationSection section = toSection(root);
        ItemFilterRules.Settings itemFilter = ItemFilterRules.parse(section);
        Map<LocationFeature, LocationRules.Rule> locations = LocationRules.parse(section);
        RekitKitResolver.validate(section);
        CustomizeRules customize = CustomizeRules.parse(
                section.getConfigurationSection("customize"), d::warn);
        return new Loaded(itemFilter, locations, customize);
    }

    /** The old validators take Bukkit sections; render the tree and read it with Bukkit. */
    private static ConfigurationSection toSection(ConfigurationNode root) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(ConfigDocumentIO.toText(root));
            return yaml;
        } catch (Exception e) {
            throw new IllegalStateException("could not read the kits config tree: " + e.getMessage(), e);
        }
    }
}
