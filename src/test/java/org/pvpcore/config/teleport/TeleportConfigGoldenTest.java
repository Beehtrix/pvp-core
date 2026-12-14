package org.pvpcore.config.teleport;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Gate 3 for batch 3b: a one-key edit against the real bundled template changes exactly that
 * line and leaves every comment byte-identical.
 */
class TeleportConfigGoldenTest {

    private static String template() throws IOException {
        try (InputStream in = TeleportConfigGoldenTest.class.getResourceAsStream("/teleport/config.yml")) {
            assertNotNull(in, "teleport/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    @Test
    void changingRespawnOptionTouchesExactlyOneLineAndKeepsComments() throws IOException {
        String template = template();
        String edited = TeleportConfigCodec.MANAGED.patchText(template,
                node -> ConfigDocumentIO.put(node, "respawn.respect-bed-and-anchor", true),
                template);

        List<String> before = List.of(template.split("\n", -1));
        List<String> after = List.of(edited.split("\n", -1));
        assertEquals(before.size(), after.size());

        List<String> changed = new ArrayList<>();
        for (int i = 0; i < before.size(); i++) {
            if (!before.get(i).equals(after.get(i))) {
                changed.add(before.get(i) + " -> " + after.get(i));
            }
        }
        assertEquals(List.of("  respect-bed-and-anchor: false ->   respect-bed-and-anchor: true"), changed);

        List<String> commentsBefore = before.stream().filter(l -> l.strip().startsWith("#")).toList();
        List<String> commentsAfter = after.stream().filter(l -> l.strip().startsWith("#")).toList();
        assertEquals(commentsBefore, commentsAfter);
    }
}
