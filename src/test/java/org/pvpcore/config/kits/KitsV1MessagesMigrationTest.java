package org.pvpcore.config.kits;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginManagerMock;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ManagedConfig;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The v1 pre-step commits kits/config.yml and messages.yml together: both change on success,
 * neither changes when anything refuses.
 */
class KitsV1MessagesMigrationTest {

    private ServerMock server;
    private PvPCorePlugin plugin;
    private Path kitsFile;
    private Path messagesFile;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        plugin = (PvPCorePlugin) ((PluginManagerMock) server.getPluginManager())
                .loadPlugin(TestPlugin.class);
        kitsFile = plugin.getDataFolder().toPath().resolve(KitsConfigCodec.RELATIVE_PATH);
        messagesFile = plugin.getDataFolder().toPath().resolve("messages.yml");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void v1MessagesMoveAndTheConfigMigrates() throws IOException {
        Files.createDirectories(kitsFile.getParent());
        Files.writeString(kitsFile, """
                max-kits: 42
                prefix: '<gray>[Kits]'
                messages:
                  player-repaired:
                    message: 'Hi %player%'
                """);

        ManagedConfig.Loaded<KitsSettings> loaded = KitsConfigCodec.load(plugin);

        assertFalse(loaded.keepPrevious());
        String kits = Files.readString(kitsFile);
        assertTrue(kits.contains("config-version: 4"), kits);
        assertTrue(kits.contains("max-slots: 42"), kits);
        assertFalse(kits.contains("prefix:"), kits);

        ConfigurationNode messages = ConfigDocumentIO.parseText(Files.readString(messagesFile));
        assertEquals("<gray>[Kits]", messages.node("pvpcore", "prefix").getString());
        assertEquals("Hi {player}", messages.node("pvpcore", "broadcast-messages", "player-repaired").getString());
    }

    @Test
    void failureLeavesBothFilesUntouched() throws IOException {
        Files.createDirectories(kitsFile.getParent());
        String kitsText = """
                prefix: '<gray>[Kits]'
                kitroom:
                  pages: 0
                """;
        Files.writeString(kitsFile, kitsText);
        String messagesText = "prefix: old\n";
        Files.writeString(messagesFile, messagesText);

        assertThrows(RuntimeException.class, () -> KitsConfigCodec.load(plugin));

        assertEquals(kitsText, Files.readString(kitsFile));
        assertEquals(messagesText, Files.readString(messagesFile));
    }

    /** Loaded by MockBukkit with a real classloader, but skips full startup. */
    public static class TestPlugin extends PvPCorePlugin {
        @Override
        public void onLoad() {
        }

        @Override
        public void onEnable() {
        }

        @Override
        public void onDisable() {
        }
    }
}
