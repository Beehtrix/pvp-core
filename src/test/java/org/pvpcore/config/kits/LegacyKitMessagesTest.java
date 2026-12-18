package org.pvpcore.config.kits;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pinned expectations for the v1 messages move. The old ConfigMigrator oracle was deleted
 * with the legacy loader, so the expected entries are written out here.
 */
class LegacyKitMessagesTest {

    private static Map<String, Object> now(String yaml) throws IOException {
        return LegacyKitMessages.extract(ConfigDocumentIO.parseText(yaml));
    }

    @Test
    void extractsEveryLegacyMessage() throws IOException {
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
        assertEquals(Map.of(
                "prefix", "<gray>[Kits]",
                "motd.message", List.of("Welcome %player%", "second"),
                "scheduled-broadcast.messages", List.of("one", "two"),
                "error.disabled-in-world", "<red>Nope",
                "broadcast-messages.player-repaired", "Hi {player} from {kitname}"
        ), now(fixture));
    }

    @Test
    void emptyTreeGivesNoEntries() throws IOException {
        assertEquals(Map.of(), now("other: 1\n"));
    }

    @Test
    void nonListMotdFails() {
        String fixture = "motd:\n  message: not-a-list\n";
        assertThrows(IOException.class, () -> now(fixture));
    }

    @Test
    void nonTextPrefixFails() {
        String fixture = "prefix:\n  - a list is not text\n";
        assertThrows(IOException.class, () -> now(fixture));
    }
}
