package org.pvpcore.features.worldgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Gate 2 for batch 3c: migration and template edits change only the expected lines. */
class WorldGenGoldenTest {

    @TempDir Path dir;

    private static String template() throws IOException {
        try (InputStream in = WorldGenGoldenTest.class.getResourceAsStream("/worldgen/config.yml")) {
            assertNotNull(in, "worldgen/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static int count(String text, String needle) {
        int count = 0;
        for (String line : text.split("\n", -1)) {
            if (line.equals(needle)) {
                count++;
            }
        }
        return count;
    }

    @Test
    void legacyMigrationKeepsEveryCommentLine() throws IOException {
        String legacy = """
                # legacy header
                # desert surface comment
                surface-y: 70
                # tier comment
                tier-height: 14
                allow-daylight-cycle: true
                # trailing note
                expected-worlds: [arena]
                """;
        Path file = dir.resolve("config.yml");
        Files.writeString(file, legacy);

        WorldGenConfigCodec.MANAGED.loadFrom(file, template());
        String out = Files.readString(file);

        for (String line : legacy.split("\n")) {
            if (line.strip().startsWith("#")) {
                assertTrue(out.contains(line.strip()),
                        "comment lost: " + line + "\n--- output ---\n" + out);
            }
        }
        assertEquals(1, count(out, "    surface-y: 70"), out);
    }

    @Test
    void templateEditChangesExactlyOneLine() throws IOException {
        String template = template();
        String edited = WorldGenConfigCodec.MANAGED.patchText(template,
                node -> ConfigDocumentIO.put(node, "enabled", true), template);

        List<String> before = List.of(template.split("\n", -1));
        List<String> after = List.of(edited.split("\n", -1));
        assertEquals(before.size(), after.size());
        List<String> changed = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            if (!before.get(i).equals(after.get(i))) {
                changed.add(before.get(i) + " -> " + after.get(i));
            }
        }
        assertEquals(List.of("enabled: false -> enabled: true"), changed);
    }
}
