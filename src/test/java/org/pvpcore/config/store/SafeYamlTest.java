package org.pvpcore.config.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class SafeYamlTest {

    @TempDir Path dir;

    @Test
    void missingFileGivesEmptyConfig() throws Exception {
        assertTrue(SafeYaml.readStrict(dir.resolve("nope.yml")).getKeys(false).isEmpty());
    }

    @Test
    void corruptFileThrowsAndIsUnchanged() throws Exception {
        Path file = dir.resolve("bad.yml");
        String content = "key: [\n  - unclosed";
        Files.writeString(file, content);
        assertThrows(SafeYaml.CorruptFileException.class, () -> SafeYaml.readStrict(file));
        assertEquals(content, Files.readString(file));
    }

    @Test
    void verifyRejectsInvalidYaml() {
        assertThrows(Exception.class, () -> SafeYaml.verify("key: [\n  - unclosed"));
    }

    @Test
    void backupsNeverOverwriteEachOther() throws Exception {
        Path file = dir.resolve("a.yml");
        Files.writeString(file, "x: 1\n");
        Path first = SafeYaml.backup(file);
        Path second = SafeYaml.backup(file);
        assertNotEquals(first, second);
        assertTrue(Files.exists(first));
        assertTrue(Files.exists(second));
    }

    @Test
    void replaceAtomicallyLeavesNoTmp() throws Exception {
        Path file = dir.resolve("a.yml");
        SafeYaml.replaceAtomically(file, "x: 1\n");
        assertEquals("x: 1\n", Files.readString(file));
        try (Stream<Path> s = Files.list(dir)) {
            assertTrue(s.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")));
        }
    }
}
