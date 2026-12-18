package org.pvpcore.config.kits;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.pvpcore.config.managed.ManagedConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class KitsConfigCodecTest {

    @TempDir Path dir;

    private static final KitsConfigCodec CODEC = new KitsConfigCodec();

    private static String template() throws IOException {
        try (InputStream in = KitsConfigCodecTest.class.getResourceAsStream("/kits/config.yml")) {
            assertNotNull(in, "kits/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private Path file(String text) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, text);
        return file;
    }

    @Test
    void templateDecodesWithNoWarnings() throws IOException {
        ConfigDiagnostics d = new ConfigDiagnostics();
        KitsSettings loaded = CODEC.decode(ConfigDocumentIO.parseText(template()), d);

        assertNotNull(loaded.itemFilter());
        assertNotNull(loaded.locations());
        assertNotNull(loaded.customize());
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void itemFilterValidatorFailureKeepsTheFile() throws IOException {
        String text = "config-version: 3\nitem-filter:\n  bogus: 1\n";
        Path file = file(text);

        assertThrows(IllegalArgumentException.class,
                () -> KitsConfigCodec.MANAGED.loadFrom(file, template()));
        assertEquals(text, Files.readString(file));
    }

    @Test
    void locationValidatorFailureKeepsTheFile() throws IOException {
        String text = "config-version: 3\nlocations:\n  menu:\n    mode: maybe\n    entries: []\n";
        Path file = file(text);

        assertThrows(IllegalArgumentException.class,
                () -> KitsConfigCodec.MANAGED.loadFrom(file, template()));
        assertEquals(text, Files.readString(file));
    }

    @Test
    void rekitValidatorFailureKeepsTheFile() throws IOException {
        String text = "config-version: 3\nrekit:\n  kill:\n    kits:\n      someworld: \"\"\n";
        Path file = file(text);

        assertThrows(IllegalArgumentException.class,
                () -> KitsConfigCodec.MANAGED.loadFrom(file, template()));
        assertEquals(text, Files.readString(file));
    }

    @Test
    void customizeBadValuesOnlyWarn() throws IOException {
        Path file = file("config-version: 3\ncustomize:\n  enabled: maybe\n");

        ManagedConfig.Loaded<KitsSettings> loaded =
                KitsConfigCodec.MANAGED.loadFrom(file, template());

        assertFalse(loaded.value().customize().enabled());
        assertTrue(loaded.warnings().stream().anyMatch(w -> w.contains("customize.enabled")),
                loaded.warnings().toString());
    }

    @Test
    void quotedVersionIsRejectedAndNotWritten() throws IOException {
        String text = "config-version: \"x\"\n";
        Path file = file(text);

        ManagedConfig.Loaded<KitsSettings> loaded =
                KitsConfigCodec.MANAGED.loadFrom(file, template());

        assertEquals(text, Files.readString(file));
        assertTrue(loaded.warnings().stream().anyMatch(w -> w.contains("config-version")),
                loaded.warnings().toString());
    }

    @Test
    void zeroVersionIsRejectedAndNotWritten() throws IOException {
        String text = "config-version: 0\n";
        Path file = file(text);

        KitsConfigCodec.MANAGED.loadFrom(file, template());

        assertEquals(text, Files.readString(file));
    }

    @Test
    void versionAboveCurrentIsNewerAndNotWritten() throws IOException {
        String text = "config-version: 5\n";
        Path file = file(text);

        ManagedConfig.Loaded<KitsSettings> loaded =
                KitsConfigCodec.MANAGED.loadFrom(file, template());

        assertEquals(ManagedConfig.Status.NEWER_VERSION, loaded.status());
        assertTrue(loaded.keepPrevious());
        assertEquals(text, Files.readString(file));
    }

    @Test
    void kitRoomPagesKeepsTheOldValidation() throws IOException {
        assertEquals(7, KitsSettingsTestSupport.of("kitroom:\n  pages: 7\n").kitRoomPages());
        assertEquals(5, KitsSettingsTestSupport.of("").kitRoomPages());
        assertThrows(IllegalArgumentException.class,
                () -> KitsSettingsTestSupport.of("kitroom:\n  pages: 0\n"));
        assertThrows(IllegalArgumentException.class,
                () -> KitsSettingsTestSupport.of("kitroom:\n  pages: 100\n"));
        assertThrows(IllegalArgumentException.class,
                () -> KitsSettingsTestSupport.of("kitroom:\n  pages: seven\n"));
    }

    @Test
    void maxKitsIsClampedAndDefaults() throws IOException {
        assertEquals(9, KitsSettingsTestSupport.of("").maxKits()); // no template merge in this helper
        assertEquals(1, KitsSettingsTestSupport.of("kits:\n  max-slots: 0\n").maxKits());
        assertEquals(99, KitsSettingsTestSupport.of("kits:\n  max-slots: 500\n").maxKits());
        assertEquals(9, KitsSettingsTestSupport.of("kits:\n  max-slots: text\n").maxKits());
    }
}
