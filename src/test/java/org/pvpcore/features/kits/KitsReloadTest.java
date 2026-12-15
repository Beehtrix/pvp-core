package org.pvpcore.features.kits;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pvpcore.config.kits.KitsConfigCodec;
import org.pvpcore.config.kits.KitsSettings;
import org.pvpcore.config.kits.KitsSettingsTestSupport;
import org.pvpcore.config.managed.ManagedConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The reload swap contract: a config that cannot be trusted keeps the previous typed set
 * (same instance), a valid one replaces the whole set.
 */
class KitsReloadTest {

    @TempDir
    Path dir;

    private static String template() throws IOException {
        try (InputStream in = KitsReloadTest.class.getResourceAsStream("/kits/config.yml")) {
            assertNotNull(in, "kits/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Path file(String text) throws IOException {
        Path file = dir.resolve("kits").resolve("config.yml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file;
    }

    private static KitsContext newContext() throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        java.lang.reflect.Field field = unsafeClass.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (KitsContext) unsafeClass.getMethod("allocateInstance", Class.class)
                .invoke(field.get(null), KitsContext.class);
    }

    @Test
    void corruptReloadKeepsThePreviousSettingsInstance() throws Exception {
        KitsContext ctx = newContext();
        KitsSettings previous = KitsSettingsTestSupport.of("enabled: true\nkits:\n  max-slots: 20\n");
        ctx.setSettings(previous);

        ManagedConfig.Loaded<KitsSettings> loaded =
                KitsConfigCodec.MANAGED.loadFrom(file("key: [unclosed\n"), template());

        assertTrue(loaded.keepPrevious());
        assertFalse(KitsLifecycle.applyReload(ctx, loaded));
        assertSame(previous, ctx.settings(), "the previous immutable snapshot must stay in place");
    }

    @Test
    void validReloadSwapsTheWholeSet() throws Exception {
        KitsContext ctx = newContext();
        ctx.setSettings(KitsSettingsTestSupport.of("enabled: true\nkits:\n  max-slots: 20\n"));

        ManagedConfig.Loaded<KitsSettings> loaded = KitsConfigCodec.MANAGED.loadFrom(
                file("config-version: 4\nkits:\n  max-slots: 33\n  load-overflow: destroy\n"),
                template());

        assertFalse(loaded.keepPrevious());
        assertTrue(KitsLifecycle.applyReload(ctx, loaded));
        assertEquals(33, ctx.settings().maxKits());
        // The whole set is swapped: enabled comes from the new file (default false), not the old true.
        assertFalse(ctx.isEnabled());
        assertEquals("destroy", ctx.settings().string("kits.load-overflow", "drop"));
    }
}
