package org.pvpcore.config.kits;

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

/** The real kits template must stay patchable: no-op unchanged, one-key edit one line, migration keeps comments. */
class KitsConfigGoldenTest {

    @TempDir Path dir;

    private static String template() throws IOException {
        try (InputStream in = KitsConfigGoldenTest.class.getResourceAsStream("/kits/config.yml")) {
            assertNotNull(in, "kits/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static List<String> changedLines(String before, String after) {
        List<String> a = List.of(before.split("\n", -1));
        List<String> b = List.of(after.split("\n", -1));
        assertEquals(a.size(), b.size(), "line count changed");
        List<String> changed = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).equals(b.get(i))) {
                changed.add(a.get(i) + " -> " + b.get(i));
            }
        }
        return changed;
    }

    @Test
    void noOpPatchLeavesTheTemplateUnchanged() throws IOException {
        String template = template();
        assertEquals(template, KitsConfigCodec.MANAGED.patchText(template, node -> { }, template));
    }

    @Test
    void oneKeyEditChangesExactlyOneLine() throws IOException {
        String template = template();
        String edited = KitsConfigCodec.MANAGED.patchText(template,
                node -> ConfigDocumentIO.put(node, "kits.load-cooldown-seconds", 7), template);

        List<String> changed = changedLines(template, edited);
        assertEquals(1, changed.size(), changed.toString());
        String comment = " # Minimum seconds between loud kit loads (commands/GUI). 0 = no cooldown.";
        assertEquals("  load-cooldown-seconds: 5" + comment + " ->   load-cooldown-seconds: 7" + comment,
                changed.get(0));
    }

    @Test
    void v1MigrationKeepsLeadingComments() throws IOException {
        String legacy = """
                # admin header
                # about kits
                max-kits: 42
                # about storage
                storage:
                  type: postgres
                """;
        Path file = dir.resolve("config.yml");
        Files.writeString(file, legacy);

        KitsConfigCodec.MANAGED.loadFrom(file, template());

        String out = Files.readString(file);
        assertTrue(out.contains("# admin header"), out);
        assertTrue(out.contains("# about kits"), out);
        assertTrue(out.contains("# about storage"), out);
        assertTrue(out.contains("config-version: 4"), out);
        assertTrue(out.contains("max-slots: 42"), out);
        // v1 postgres goes through the v1 rule, then the v2 rule sees sqlite.
        assertTrue(out.contains("type: sqlite"), out);
    }
}
