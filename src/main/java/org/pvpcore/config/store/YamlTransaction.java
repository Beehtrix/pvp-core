package org.pvpcore.config.store;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * All-or-nothing edits across one or more YAML files.
 *
 * Phase 1 reads, edits and verifies every file in memory. Nothing on disk changes.
 * Phase 2 backs up each existing file, then replaces it. If any step fails, every
 * file already replaced is restored from its backup, and files that did not exist
 * before the transaction are deleted.
 */
public final class YamlTransaction {

    private record Edit(Path file, Consumer<YamlConfiguration> change) {
    }

    private record Staged(Path file, String text, boolean existed) {
    }

    private final List<Edit> edits = new ArrayList<>();

    public YamlTransaction edit(Path file, Consumer<YamlConfiguration> change) {
        edits.add(new Edit(file.toAbsolutePath().normalize(), change));
        return this;
    }

    public void commit() throws IOException {
        // Phase 1: no disk writes.
        List<Staged> staged = new ArrayList<>();
        for (Edit edit : edits) {
            YamlConfiguration yaml = SafeYaml.readStrict(edit.file());
            edit.change().accept(yaml);
            String text = yaml.saveToString();
            SafeYaml.verify(text);
            staged.add(new Staged(edit.file(), text, Files.exists(edit.file())));
        }

        // Phase 2: backup, replace, roll back on failure.
        Map<Path, Path> backupOf = new HashMap<>();
        List<Path> replaced = new ArrayList<>();
        try {
            for (Staged s : staged) {
                if (s.existed()) {
                    backupOf.put(s.file(), SafeYaml.backup(s.file()));
                }
            }
            for (Staged s : staged) {
                SafeYaml.replaceAtomically(s.file(), s.text());
                replaced.add(s.file());
            }
        } catch (IOException | RuntimeException failure) {
            rollback(replaced, backupOf, failure);
            throw failure instanceof IOException io ? io : new IOException(failure);
        }
    }

    private static void rollback(List<Path> replaced, Map<Path, Path> backupOf, Throwable cause) {
        for (Path file : replaced) {
            try {
                Path backup = backupOf.get(file);
                if (backup != null) {
                    Files.copy(backup, file, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    Files.deleteIfExists(file);
                }
            } catch (IOException rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
    }
}
