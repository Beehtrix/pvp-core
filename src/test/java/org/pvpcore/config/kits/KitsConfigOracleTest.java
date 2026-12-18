package org.pvpcore.config.kits;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ConfigMigration;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pinned expectations for the managed migration path. The old ConfigSchema oracle was deleted
 * with the legacy loader, so each fixture asserts its expected leaves directly. The fixtures
 * are the ones the oracle used.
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

    /** The managed steps for that version, then the template merge ManagedConfig does. */
    private static ConfigurationNode migrate(String fixture, int version) throws IOException {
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

    private static Object at(ConfigurationNode root, String dotted) {
        return root.node((Object[]) dotted.split("\\.")).raw();
    }

    private static void assertLeaf(ConfigurationNode root, String path, Object expected) {
        assertEquals(expected, at(root, path), path);
    }

    private static void assertAbsent(ConfigurationNode root, String path) {
        assertNull(at(root, path), path + " should be gone");
    }

    @Test
    void templateIsVersionFour() throws IOException {
        assertEquals(4, ConfigDocumentIO.parseText(TEMPLATE).node("config-version").getInt());
    }

    @Test
    void v1RenamedKeys() throws IOException {
        ConfigurationNode root = migrate("""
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
                """, 1);
        assertLeaf(root, "kits.max-slots", 42);
        assertLeaf(root, "motd.delay-seconds", 7);
        assertLeaf(root, "broadcasts.use-display-name", true);
        assertLeaf(root, "kits.load.heal", true);
        assertLeaf(root, "kits.load.feed", true);
        assertLeaf(root, "regear.modes.rg", "shulker");
        assertLeaf(root, "regear.command-cooldown-seconds", 9);
        assertAbsent(root, "max-kits");
    }

    @Test
    void storageRuleDiffersByVersion() throws IOException {
        // v1 mapped "postgres" to sqlite; from v2 on it means postgresql.
        ConfigurationNode v1 = migrate("config-version: 1\nstorage:\n  type: postgres\n", 1);
        assertEquals("sqlite", v1.node("storage", "type").getString());
        ConfigurationNode v2 = migrate("config-version: 2\nstorage:\n  type: postgres\n", 2);
        assertEquals("postgresql", v2.node("storage", "type").getString());
    }

    @Test
    void broadcastKitMessagesFalse() throws IOException {
        ConfigurationNode root = migrate("""
                feature:
                  broadcast-kit-messages: false
                broadcasts:
                  actions:
                    player-loaded-private-kit:
                      enabled: true
                """, 2);
        assertLeaf(root, "broadcasts.enabled", false);
        assertLeaf(root, "broadcasts.actions.player-loaded-private-kit.enabled", false);
    }

    @Test
    void rekitOnKillAndSubKeys() throws IOException {
        ConfigurationNode root = migrate("""
                feature:
                  rekit-on-kill: true
                  rekit-on-kill-delay: 20
                """, 2);
        assertLeaf(root, "rekit.kill.enabled", true);
        // No rename rule ever covered this key: it stays as it was (unchanged behaviour).
        assertLeaf(root, "feature.rekit-on-kill-delay", 20);
        assertAbsent(root, "feature.rekit-on-kill");
    }

    @Test
    void messagesKeysMove() throws IOException {
        ConfigurationNode root = migrate("""
                messages:
                  player-repaired:
                    message: "Hi %player%"
                """, 2);
        assertLeaf(root, "broadcasts.actions.player-repaired.message", "Hi %player%");
        assertAbsent(root, "messages.player-repaired.message");
    }

    @Test
    void legacyWorldLists() throws IOException {
        ConfigurationNode root = migrate("""
                restrictions:
                  disabled-worlds:
                    - world_nether
                rekit:
                  kill:
                    world-whitelist:
                      - arena
                    world-blacklist:
                      - spleef
                """, 2);
        assertLeaf(root, "locations.global.mode", "deny");
        assertEquals(List.of("world_nether"), at(root, "locations.global.entries"));
        // A nonempty whitelist wins over the blacklist.
        assertLeaf(root, "locations.rekit-kill.mode", "allow");
        assertEquals(List.of("arena"), at(root, "locations.rekit-kill.entries"));
        assertAbsent(root, "restrictions.disabled-worlds");
        assertAbsent(root, "rekit.kill.world-whitelist");
    }

    @Test
    void legacyAntiExploit() throws IOException {
        ConfigurationNode root = migrate("""
                anti-exploit:
                  only-allow-kitroom-items: true
                  import-filter: true
                """, 2);
        assertLeaf(root, "item-filter.enabled", true);
        assertLeaf(root, "item-filter.kit-room-only", true);
        assertLeaf(root, "item-filter.filter-imports", true);
        assertLeaf(root, "item-filter.filter-saves", false);
        assertLeaf(root, "item-filter.allow-unbreakable", true);
        assertAbsent(root, "anti-exploit.only-allow-kitroom-items");
    }

    @Test
    void bundledPublicKitsAreKeptOnUpgrade() throws IOException {
        // Decision recorded in docs/config-refactor-plan.md (step 4): the managed path keeps the
        // template merge, so bundled public kit definitions an admin never deleted are re-added
        // on upgrade. The old path replaced the whole section with the user's copy.
        ConfigurationNode now = migrate("config-version: 2\npublickits:\n  crystal:\n    name: Mine\n", 2);
        assertEquals("Mace", now.node("publickits", "mace", "name").getString());
        assertEquals("Mine", now.node("publickits", "crystal", "name").getString());
    }

    @Test
    void legacyAndNewKeyTogetherFails() {
        String fixture = """
                config-version: 2
                restrictions:
                  disabled-worlds: [world]
                locations:
                  global:
                    mode: allow
                    entries: []
                """;
        assertThrows(IllegalArgumentException.class, () -> migrate(fixture, 2));
    }
}
