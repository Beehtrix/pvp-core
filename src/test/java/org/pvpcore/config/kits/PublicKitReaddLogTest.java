package org.pvpcore.config.kits;

import org.junit.jupiter.api.Test;
import org.pvpcore.config.managed.ConfigDocumentIO;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The publickit re-add must be one info line per id, and silent for ids that were kept. */
class PublicKitReaddLogTest {

    private static final class Capture extends Handler {
        private final List<LogRecord> records = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            records.add(record);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }

    private static List<String> logged(ConfigurationNode before, ConfigurationNode after) {
        Logger logger = Logger.getLogger("kits-readd-" + System.nanoTime());
        Capture capture = new Capture();
        logger.addHandler(capture);
        logger.setUseParentHandlers(false);
        try {
            KitsConfigCodec.logReaddedPublicKits(logger, before, after);
        } finally {
            logger.removeHandler(capture);
        }
        return capture.records.stream()
                .filter(record -> record.getLevel() == Level.INFO)
                .map(LogRecord::getMessage)
                .toList();
    }

    @Test
    void logsOneInfoLinePerReaddedIdAndNothingForKeptOnes() throws Exception {
        ConfigurationNode before = ConfigDocumentIO.parseText("""
                publickits:
                  crystal:
                    name: Crystal
                  sword:
                    name: Sword
                """);
        ConfigurationNode after = ConfigDocumentIO.parseText("""
                publickits:
                  crystal:
                    name: Crystal
                  mace:
                    name: Mace
                  sword:
                    name: Sword
                """);

        assertEquals(List.of("kits: re-added bundled public kit 'mace' on upgrade"),
                logged(before, after));
    }

    @Test
    void nothingIsLoggedWhenNoIdAppeared() throws Exception {
        ConfigurationNode tree = ConfigDocumentIO.parseText("publickits:\n  crystal:\n    name: Crystal\n");
        assertTrue(logged(tree, tree).isEmpty());
    }
}
