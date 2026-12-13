package org.pvpcore.features.combat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Server-independent half of the pilot's upgrade verification, run against the real bundled
 * combat template: an admin's values survive a version stamp, a deleted section gets its
 * defaults back, and comments outside the changed lines are untouched.
 */
class CombatTemplateUpgradeTest {

    @TempDir Path dir;

    private static String template() throws IOException {
        try (InputStream in = CombatTemplateUpgradeTest.class.getResourceAsStream("/combat/config.yml")) {
            assertNotNull(in, "combat/config.yml is not on the test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static String withoutLine(String text, String line) {
        List<String> out = new ArrayList<>(List.of(text.split("\n", -1)));
        assertTrue(out.remove(line), "line not in template: " + line);
        return String.join("\n", out);
    }

    private long backups() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().contains(".bak-")).count();
        }
    }

    @Test
    void missingVersionIsStampedAndAdminValuesKept() throws IOException {
        String template = template();
        // An existing install: no version key, admin changed the penalty to none.
        String original = withoutLine(template, "config-version: 1")
                .replace("  mode: drop", "  mode: none");
        Path file = dir.resolve("config.yml");
        Files.writeString(file, original);

        var loaded = CombatConfigCodec.MANAGED.loadFrom(file, template);

        assertEquals(org.pvpcore.config.managed.ManagedConfig.Status.OK, loaded.status());
        assertEquals(PenaltyMode.NONE, loaded.value().penaltyMode(), "admin value must win over the default");
        String after = Files.readString(file);
        assertTrue(after.contains("  mode: none"), after);
        // Only the version key is appended, with the template's comment; nothing else moves.
        assertEquals(original.stripTrailing() + "\n"
                        + "# Schema version of this file. Managed by PvPCore; do not edit.\n"
                        + "config-version: 1\n",
                after);
        assertEquals(1, backups());
    }

    @Test
    void deletedSectionGetsItsDefaultsBack() throws IOException {
        String template = template();
        // An admin removed the whole penalty block, comments included.
        int from = template.indexOf("# Penalty for logging out");
        int to = template.indexOf("# Extra tag triggers");
        assertTrue(from >= 0 && to > from, "penalty block not found in the template");
        String original = template.substring(0, from) + template.substring(to);
        Path file = dir.resolve("config.yml");
        Files.writeString(file, original);

        var loaded = CombatConfigCodec.MANAGED.loadFrom(file, template);

        assertEquals(PenaltyMode.DROP, loaded.value().penaltyMode());
        String after = Files.readString(file);
        assertTrue(after.contains("penalty:\n  mode: drop"), after);
        // The rest of the file is untouched apart from the appended block.
        assertTrue(after.startsWith(original.stripTrailing()), after);
    }

    @Test
    void corruptFileIsLeftByteIdentical() throws IOException {
        String template = template();
        String broken = template + "broken: [unclosed\n";
        Path file = dir.resolve("config.yml");
        Files.writeString(file, broken);

        var loaded = CombatConfigCodec.MANAGED.loadFrom(file, template);

        assertTrue(loaded.keepPrevious());
        assertEquals(broken, Files.readString(file));
        assertEquals(PenaltyMode.DROP, loaded.value().penaltyMode(), "defaults are used");
        assertEquals(0, backups());
    }
}
