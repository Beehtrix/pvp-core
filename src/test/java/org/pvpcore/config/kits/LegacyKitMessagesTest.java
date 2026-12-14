package org.pvpcore.config.kits;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Oracle test for the pure extraction of the v1 messages move. */
class LegacyKitMessagesTest {

    private static final ConfigMigrator MIGRATOR = new ConfigMigrator(null);

    private static YamlConfiguration load(String yaml) throws IOException {
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(yaml);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IOException(e);
        }
        return config;
    }

    private static Map<String, Object> old(String yaml) throws IOException {
        return MIGRATOR.legacyMessages(load(yaml));
    }

    private static Map<String, Object> now(String yaml) throws IOException {
        return LegacyKitMessages.extract(ConfigDocumentIO.parseText(yaml));
    }

    @Test
    void matchesTheOldExtraction() throws IOException {
        String fixture = """
                prefix: '<gray>[Kits]'
                motd:
                  message:
                    - 'Welcome %player%'
                    - second
                scheduled-broadcast:
                  messages: [one, two]
                disabled-command-message: '&cNope'
                messages:
                  player-repaired:
                    message: 'Hi %player% from %kitname%'
                """;
        assertEquals(old(fixture), now(fixture));
    }

    @Test
    void emptyTreeGivesNoEntries() throws IOException {
        assertEquals(Map.of(), old("other: 1\n"));
        assertEquals(Map.of(), now("other: 1\n"));
    }

    @Test
    void nonListMotdFailsInBoth() {
        String fixture = "motd:\n  message: not-a-list\n";
        assertThrows(IOException.class, () -> old(fixture));
        assertThrows(IOException.class, () -> now(fixture));
    }

    @Test
    void nonTextPrefixFailsInBoth() {
        String fixture = "prefix:\n  - a list is not text\n";
        assertThrows(IOException.class, () -> old(fixture));
        assertThrows(IOException.class, () -> now(fixture));
    }
}
