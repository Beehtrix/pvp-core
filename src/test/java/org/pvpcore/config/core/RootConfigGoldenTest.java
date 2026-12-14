package org.pvpcore.config.core;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Gate 2 for batch 3d: one toggle edit changes exactly that line and no comment. */
class RootConfigGoldenTest {

    private static String template() throws IOException {
        try (InputStream in = RootConfigGoldenTest.class.getResourceAsStream("/config.yml")) {
            assertNotNull(in, "config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    @Test
    void toggleEditChangesExactlyOneLine() throws IOException {
        String template = template();
        String original = template.replace("  clumps:\n    enabled: false", "  clumps:\n    enabled: true");
        assertNotEquals(template, original, "clumps toggle not found in the template");

        String edited = RootConfigCodec.MANAGED.patchText(original,
                node -> ConfigDocumentIO.put(node, "mechanics.clumps.enabled", false), template);

        List<String> before = List.of(original.split("\n", -1));
        List<String> after = List.of(edited.split("\n", -1));
        assertEquals(before.size(), after.size());
        List<String> changed = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            if (!before.get(i).equals(after.get(i))) {
                changed.add(before.get(i) + " -> " + after.get(i));
            }
        }
        assertEquals(List.of("    enabled: true ->     enabled: false"), changed);

        List<String> commentsBefore = before.stream().filter(l -> l.strip().startsWith("#")).toList();
        List<String> commentsAfter = after.stream().filter(l -> l.strip().startsWith("#")).toList();
        assertEquals(commentsBefore, commentsAfter);
    }
}
