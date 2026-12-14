package org.pvpcore.config.store;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * All-or-nothing edits across one or more files.
 *
 * Phase 1 computes the new text of every file in memory. Nothing on disk changes.
 * Phase 2 backs up each existing file, then replaces it. If any step fails, every file
 * already replaced is restored from its backup, and files that did not exist before the
 * transaction are deleted.
 */
public final class YamlTransaction {

    /** Computes the new text of one file from its current text. Throw to abort the whole transaction. */
    @FunctionalInterface
    public interface TextEdit {
        String apply(String currentText) throws IOException;
    }

    private record Edit(Path file, TextEdit edit) {
    }

    private record Staged(Path file, String text, boolean existed) {
    }

    private final List<Edit> edits = new ArrayList<>();
    private final java.util.Set<Path> targets = new java.util.HashSet<>();

    /**
     * Structured edit through Bukkit YAML. Rewrites the whole file, so comments are lost.
     * Kept for the profile files that have not migrated yet.
     */
    public YamlTransaction edit(Path file, Consumer<YamlConfiguration> change) {
        Path target = file.toAbsolutePath().normalize();
        register(target);
        edits.add(new Edit(target, current -> {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(current);
            } catch (InvalidConfigurationException e) {
                throw new SafeYaml.CorruptFileException(target, e);
            }
            change.accept(yaml);
            return yaml.saveToString();
        }));
        return this;
    }

    /** Comment-preserving edit. The transform receives the current text and returns the new text. */
    public YamlTransaction editText(Path file, TextEdit transform) {
        Path target = file.toAbsolutePath().normalize();
        register(target);
        edits.add(new Edit(target, transform));
        return this;
    }

    /** Two edits of one file would both start from the same text and silently lose the first. */
    private void register(Path target) {
        if (!targets.add(target)) {
            throw new IllegalArgumentException("the same file is edited twice in one transaction: " + target);
        }
    }

    public void commit() throws IOException {
        // Phase 1: compute and verify every new text. No disk writes.
        List<Staged> staged = new ArrayList<>();
        for (Edit edit : edits) {
            boolean existed = Files.exists(edit.file());
            String current = existed ? Files.readString(edit.file(), StandardCharsets.UTF_8) : "";
            String text;
            try {
                text = edit.edit().apply(current);
            } catch (RuntimeException e) {
                throw new IOException("could not prepare " + edit.file().getFileName()
                        + ": " + e.getMessage(), e);
            }
            SafeYaml.verify(text);
            staged.add(new Staged(edit.file(), text, existed));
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
