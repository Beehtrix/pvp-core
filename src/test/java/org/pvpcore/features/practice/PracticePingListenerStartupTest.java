package org.pvpcore.features.practice;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.pvpcore.PvPCorePlugin;
import org.pvpcore.features.practice.config.PracticeConfig;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class PracticePingListenerStartupTest {

    private ServerMock server;
    private PracticeModule module;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        PvPCorePlugin plugin = (PvPCorePlugin) server.getPluginManager().loadPlugin(TestPlugin.class);
        module = new PracticeModule(plugin);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void noManagerNoOp() {
        assertFalse(module.tryStartPingListener());
    }

    @Test
    void packetEventsAbsentNoOp() throws Exception {
        PracticeConfig config = PracticeConfig.from(new YamlConfiguration());
        setField("config", config);
        setField("manager", new PracticeManager(module.plugin(), config, null));
        assertFalse(module.tryStartPingListener(), "PE absent must fail closed");
        assertFalse(module.tryStartPingListener(), "double call must stay a no-op");
        assertNull(getField("pingListener"));
    }

    private void setField(String name, Object value) throws Exception {
        Field field = PracticeModule.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(module, value);
    }

    private Object getField(String name) throws Exception {
        Field field = PracticeModule.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(module);
    }

    /** Loaded by MockBukkit so it has a real plugin classloader, but skips the full startup. */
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
