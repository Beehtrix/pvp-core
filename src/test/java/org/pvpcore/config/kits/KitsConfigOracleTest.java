package org.pvpcore.config.kits;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ConfigMigration;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Oracle test: the old ConfigSchema path is still in the tree, so compare its output with the
 * managed migration steps plus the template merge ManagedConfig performs afterwards.
 * config-version is ignored (old path stamps 3, managed stamps 4).
 */
class KitsConfigOracleTest {

    private static final String TEMPLATE = templateText();

    private static String templateText() {
        try (InputStream in = KitsConfigOracleTest.class.getResourceAsStream("/kits/config.yml")) {
            assertNotNull(in, "kits/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static YamlConfiguration load(String yaml) throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IOException(e);
        }
        return config;
    }

    /** The old path exactly as ConfigMigrator uses it for this version. */
    private static ConfigurationNode oldPath(String fixture, int version) throws IOException {
        YamlConfiguration old = load(fixture);
        YamlConfiguration result;
        if (version >= 3) {
            ConfigSchema.upgradeLocations(old);
            ConfigSchema.upgradeItemFilter(old);
            result = old;
        } else {
            result = ConfigSchema.upgrade(old, load(TEMPLATE));
        }
        ConfigurationNode node = ConfigDocumentIO.parseText(result.saveToString());
        if (version >= 3) {
            // The production loader merges the template after ConfigMigrator returns.
            ConfigDocumentIO.mergeMissing(node, ConfigDocumentIO.parseText(TEMPLATE));
        }
        return node;
    }

    /** The managed steps for that version, then the template merge ManagedConfig does. */
    private static ConfigurationNode newPath(String fixture, int version) throws IOException {
        ConfigurationNode root = ConfigDocumentIO.parseText(fixture);
        int from = Math.max(1, version);
        for (ConfigMigration migration : KitsConfigMigrations.all()) {
            if (migration.from() >= from) {
                try {
                    migration.step().apply(root);
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        }
        ConfigDocumentIO.mergeMissing(root, ConfigDocumentIO.parseText(TEMPLATE));
        return root;
    }

    private static void assertSameAsOracle(String name, int version, String fixture) throws IOException {
        assertSameTree(oldPath(fixture, version), newPath(fixture, version), "");
    }

    private static Object normalize(Object raw) {
        if (raw instanceof Number number) {
            return new BigDecimal(number.toString()).stripTrailingZeros();
        }
        if (raw instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object item : list) {
                out.add(normalize(item));
            }
            return out;
        }
        return raw;
    }

    /**
     * Empty maps the old upgrade drops (it flattens locations and item-filter to leaves), where
     * an empty map and an absent key are provably equivalent. Readers: ItemFilterRules.child()
     * returns null when absent and an empty section for {@code {}}, then iterates getKeys():
     * identical for item-filter.enchantments.max-levels, item-filter.potions.effects and
     * item-filter.overrides. Do not widen this set without the same reader check.
     */
    private static final java.util.Set<String> EMPTY_MAP_EQUIVALENT = java.util.Set.of(
            "item-filter.enchantments.max-levels",
            "item-filter.potions.effects",
            "item-filter.overrides");

    private static void assertSameTree(ConfigurationNode expected, ConfigurationNode actual, String path) {
        boolean emptyMap = (expected.isMap() && expected.childrenMap().isEmpty())
                || (actual.isMap() && actual.childrenMap().isEmpty());
        if (EMPTY_MAP_EQUIVALENT.contains(path) && emptyMap && (expected.virtual() || actual.virtual())) {
            return;
        }
        if (expected.isMap() || actual.isMap()) {
            assertTrue(expected.isMap(), path + ": old-path side is not a map, raw=" + expected.raw());
            assertTrue(actual.isMap(), path + ": managed side is not a map, raw=" + actual.raw());
            TreeSet<Object> keys = new TreeSet<>(Comparator.comparing(String::valueOf));
            keys.addAll(expected.childrenMap().keySet());
            keys.addAll(actual.childrenMap().keySet());
            for (Object key : keys) {
                String name = String.valueOf(key);
                if (path.isEmpty() && name.equals("config-version")) {
                    continue;
                }
                assertSameTree(expected.node(key), actual.node(key),
                        path.isEmpty() ? name : path + "." + name);
            }
            return;
        }
        assertEquals(normalize(expected.raw()), normalize(actual.raw()), path);
    }

    // ------------------------------------------------------------------ fixtures

    @Test
    void v1RenamedKeys() throws IOException {
        assertSameAsOracle("v1-renamed", 1, """
                max-kits: 42
                motd:
                  delay: 7
                use-display-name: true
                feature:
                  set-health-on-kit-load: true
                  set-hunger-on-kit-load: true
                regear:
                  rg-mode: shulker
                  command-cooldown: 9
                """);
    }

    @Test
    void storageRuleDiffersByVersion() throws IOException {
        // The version key is in the file: the old path derives the version from it.
        assertSameAsOracle("v1-postgres", 1, "config-version: 1\nstorage:\n  type: postgres\n");
        String v2 = "config-version: 2\nstorage:\n  type: postgres\n";
        assertSameAsOracle("v2-postgres", 2, v2);
        // The old code really does map postgres differently for v1 and v2+.
        assertEquals("sqlite", oldPath("config-version: 1\nstorage:\n  type: postgres\n", 1)
                .node("storage", "type").getString());
        assertEquals("postgresql", oldPath(v2, 2).node("storage", "type").getString());
    }

    @Test
    void broadcastKitMessagesFalse() throws IOException {
        assertSameAsOracle("broadcast-kit-messages", 2, """
                feature:
                  broadcast-kit-messages: false
                broadcasts:
                  actions:
                    player-loaded-private-kit:
                      enabled: true
                """);
    }

    @Test
    void rekitOnKillAndSubKeys() throws IOException {
        assertSameAsOracle("rekit-on-kill", 2, """
                feature:
                  rekit-on-kill: true
                  rekit-on-kill-delay: 20
                """);
    }

    @Test
    void messagesKeysMove() throws IOException {
        assertSameAsOracle("messages", 2, """
                messages:
                  player-repaired:
                    message: "Hi %player%"
                """);
    }

    @Test
    void legacyWorldLists() throws IOException {
        assertSameAsOracle("legacy-worlds", 2, """
                restrictions:
                  disabled-worlds:
                    - world_nether
                rekit:
                  kill:
                    world-whitelist:
                      - arena
                    world-blacklist:
                      - spleef
                """);
    }

    @Test
    void legacyAntiExploit() throws IOException {
        assertSameAsOracle("legacy-anti-exploit", 2, """
                anti-exploit:
                  only-allow-kitroom-items: true
                  import-filter: true
                """);
    }

    @Test
    void bundledPublicKitsAreKeptOnUpgrade() throws IOException {
        // Decision recorded in docs/config-refactor-plan.md (step 4): the managed path keeps the
        // template merge, so bundled public kit definitions an admin never deleted are re-added
        // on upgrade. The old path replaced the whole section with the user's copy.
        String fixture = "config-version: 2\npublickits:\n  crystal:\n    name: Mine\n";

        assertTrue(oldPath(fixture, 2).node("publickits", "mace").virtual(),
                "old path drops bundled entries");

        ConfigurationNode now = newPath(fixture, 2);
        assertEquals("Mace", now.node("publickits", "mace", "name").getString());
        assertEquals("Mine", now.node("publickits", "crystal", "name").getString());
    }

    @Test
    void legacyAndNewKeyTogetherFailsInBoth() throws IOException {
        String fixture = """
                config-version: 2
                restrictions:
                  disabled-worlds: [world]
                locations:
                  global:
                    mode: allow
                    entries: []
                """;
        assertThrows(IllegalArgumentException.class, () -> oldPath(fixture, 2));
        assertThrows(IllegalArgumentException.class, () -> newPath(fixture, 2));
    }
}
