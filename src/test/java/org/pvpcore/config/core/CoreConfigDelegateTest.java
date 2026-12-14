package org.pvpcore.config.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.plugin.PluginMock;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The failure case replaces the target with a directory, which cannot be written on any
 * platform (a read-only file can: the rename succeeds for root on Linux CI).
 */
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
    void failedWriteLeavesValueUnchanged() throws Exception {
        CoreConfig config = new CoreConfig(plugin);
        Path target = file();
        Files.delete(target);
        Files.createDirectory(target);

        assertFalse(config.setEnabled("clumps", true));
        assertFalse(config.isEnabled("clumps", false), "in-memory value must not change on failure");
    }

    @Test
    void refusalToPatchReturnsFalseAndLeavesValueUnchanged() throws Exception {
        CoreConfig config = new CoreConfig(plugin);
        // A block scalar is outside the patcher's supported subset: the write attempt must
        // return false (not throw), because MechanicRegistry calls it after the toggle.
        String withBlock = Files.readString(file()).replace(
                "config-version: 1", "motd: |\n  not patchable\nconfig-version: 1");
        Files.writeString(file(), withBlock);

        assertFalse(config.setEnabled("clumps", true));
        assertFalse(config.isEnabled("clumps", false));
        assertEquals(withBlock, Files.readString(file()));
    }
}
