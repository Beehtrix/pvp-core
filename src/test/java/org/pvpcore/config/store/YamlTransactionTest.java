package org.pvpcore.config.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class YamlTransactionTest {

    @TempDir Path dir;

    @Test
    void throwingEditInPhase1ChangesNoFile() throws Exception {
        Path a = dir.resolve("a.yml"); Files.writeString(a, "x: 1\n");
        Path b = dir.resolve("b.yml"); Files.writeString(b, "y: 2\n");
        YamlTransaction tx = new YamlTransaction()
                .edit(a, y -> y.set("x", 99))
                .edit(b, y -> { throw new IllegalStateException("boom"); });
        assertThrows(IllegalStateException.class, tx::commit);
        assertEquals("x: 1\n", Files.readString(a));
        assertEquals("y: 2\n", Files.readString(b));
    }

    // Second file read-only: phase 1 reads it fine, phase 2's atomic replace fails
    // (on Windows the rename onto a read-only target is denied) after file 1 was replaced.
    private Path readOnlySecond() throws Exception {
        Path b = dir.resolve("b.yml"); Files.writeString(b, "y: 2\n");
        b.toFile().setReadOnly();
        return b;
    }

    @Test
    void failureOnSecondFileRestoresFirst() throws Exception {
        Path a = dir.resolve("a.yml"); Files.writeString(a, "x: 1\n");
        Path b = readOnlySecond();
        YamlTransaction tx = new YamlTransaction()
                .edit(a, y -> y.set("x", 99))
                .edit(b, y -> y.set("y", 3));
        assertThrows(Exception.class, tx::commit);
        assertEquals("x: 1\n", Files.readString(a));
    }

    @Test
    void newFileDeletedOnRollback() throws Exception {
        Path a = dir.resolve("new.yml");
        Path b = readOnlySecond();
        YamlTransaction tx = new YamlTransaction()
                .edit(a, y -> y.set("x", 1))
                .edit(b, y -> y.set("y", 3));
        assertThrows(Exception.class, tx::commit);
        assertFalse(Files.exists(a));
    }
}
