package org.pvpcore.mechanic.knockbacksync;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;
import org.pvpcore.config.core.CoreConfig;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * B20: the stored-toggle fallback must be the registry default ({@link KnockbackSyncMechanic#defaultEnabled()}),
 * never a hardcoded literal.
 */
class KnockbackSyncDefaultTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void fallbackUsesRegistryDefaultWhenConfigIsCorrupt() throws Exception {
        PluginMock plugin = MockBukkit.createMockPlugin("pvp-core");
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "broken: [unclosed\n");
        CoreConfig config = new CoreConfig(plugin);
        KnockbackSyncMechanic mechanic = new KnockbackSyncMechanic();

        assertTrue(mechanic.wantsEnabled(config, true), "a true registry default must be honoured");
        assertFalse(mechanic.wantsEnabled(config, false));
    }

    @Test
    void storedValueWinsOverRegistryDefault() throws Exception {
        PluginMock plugin = MockBukkit.createMockPlugin("pvp-core");
        Path file = plugin.getDataFolder().toPath().resolve("config.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "mechanics:\n  knockbacksync:\n    enabled: false\n");
        CoreConfig config = new CoreConfig(plugin);

        assertFalse(new KnockbackSyncMechanic().wantsEnabled(config, true));
    }
}
