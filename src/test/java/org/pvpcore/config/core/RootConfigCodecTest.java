package org.pvpcore.config.core;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDiagnostics;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RootConfigCodecTest {

    private static final RootConfigCodec CODEC = new RootConfigCodec();

    private static ConfigurationNode parse(String yaml) throws IOException {
        return ConfigDocumentIO.parseText(yaml);
    }

    private static String template() throws IOException {
        try (InputStream in = RootConfigCodecTest.class.getResourceAsStream("/config.yml")) {
            assertNotNull(in, "config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void templateDecodesToCurrentDefaults() throws IOException {
        ConfigDiagnostics d = new ConfigDiagnostics();
        RootConfig c = CODEC.decode(parse(template()), d);

        assertFalse(c.debug());
        assertFalse(c.commandBridgeEnabled());
        assertEquals(15, c.mechanicToggles().size());
        assertTrue(c.mechanicToggles().values().stream().noneMatch(Boolean::booleanValue),
                c.mechanicToggles().toString());
        assertEquals(Optional.of(List.of("ARROW", "SPECTRAL_ARROW")), c.legacyProjectilesEntities());
        assertEquals(Optional.of(List.of()), c.noSpreadEntities());
        assertTrue(d.warnings().isEmpty(), d.warnings().toString());
    }

    @Test
    void commandBridgeMissingKeyIsFalse() throws IOException {
        // The code reads this key with default false and the template ships false; the spec's
        // "true" was corrected to match both.
        assertFalse(CODEC.decode(parse(""), new ConfigDiagnostics()).commandBridgeEnabled());
    }

    @Test
    void corruptToggleFallsBackToMechanicDefaultWithWarning() throws IOException {
        ConfigDiagnostics d = new ConfigDiagnostics();
        RootConfig c = CODEC.decode(parse("mechanics:\n  clumps:\n    enabled: maybe\n"), d);

        assertFalse(c.mechanicToggles().containsKey("clumps"), "corrupt value must be dropped");
        assertTrue(c.mechanicToggles().getOrDefault("clumps", true), "caller's default must apply");
        assertTrue(d.warnings().stream().anyMatch(w -> w.startsWith("mechanics.clumps.enabled")),
                d.warnings().toString());
    }

    @Test
    void absentEntitiesVersusExplicitEmpty() throws IOException {
        RootConfig absent = CODEC.decode(parse(""), new ConfigDiagnostics());
        assertEquals(Optional.empty(), absent.legacyProjectilesEntities());
        assertEquals(Optional.empty(), absent.noSpreadEntities());

        RootConfig explicit = CODEC.decode(parse(
                "mechanics:\n  legacyprojectiles:\n    entities: []\n  nospread:\n    entities: []\n"),
                new ConfigDiagnostics());
        assertEquals(Optional.of(List.of()), explicit.legacyProjectilesEntities());
        assertEquals(Optional.of(List.of()), explicit.noSpreadEntities());
    }

    @Test
    void debugWrongTypeFallsBack() throws IOException {
        ConfigDiagnostics d = new ConfigDiagnostics();
        assertFalse(CODEC.decode(parse("debug: maybe\n"), d).debug());
        assertTrue(d.warnings().stream().anyMatch(w -> w.startsWith("debug")));
    }
}
