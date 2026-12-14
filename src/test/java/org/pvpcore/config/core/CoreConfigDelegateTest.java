package org.pvpcore.config.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CoreConfigDelegateTest {

    private PluginMock plugin;

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
        plugin = MockBukkit.createMockPlugin("pvp-core");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Path file() {
        return plugin.getDataFolder().toPath().resolve("config.yml");
    }

    @Test
    void setEnabledRoundTripsThroughTheFile() throws Exception {
        CoreConfig config = new CoreConfig(plugin);
        assertFalse(config.isEnabled("clumps", false));

        assertTrue(config.setEnabled("clumps", true));

        assertTrue(config.isEnabled("clumps", false));
        assertTrue(Files.readString(file()).contains("  clumps:\n    enabled: true"),
                Files.readString(file()));
    }

    @Test
    void failedWriteLeavesFileAndValueUnchanged() throws Exception {
        CoreConfig config = new CoreConfig(plugin);
        String before = Files.readString(file());
        file().toFile().setReadOnly();
        try {
            assertFalse(config.setEnabled("clumps", true));
            assertFalse(config.isEnabled("clumps", false), "in-memory value must not change on failure");
        } finally {
            file().toFile().setWritable(true);
        }
        assertEquals(before, Files.readString(file()));
    }
}
