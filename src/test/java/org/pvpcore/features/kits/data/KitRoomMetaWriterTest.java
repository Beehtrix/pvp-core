package org.pvpcore.features.kits.data;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitRoomMetaWriterTest {

    @Test
    void newestSnapshotWinsEvenWhenTheFirstWriteIsSlow() throws Exception {
        List<String> written = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        KitRoomMetaWriter writer = new KitRoomMetaWriter(Logger.getLogger("test"), text -> {
            if (text.equals("one")) {
                firstStarted.countDown();
                try {
                    releaseFirst.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            written.add(text);
        });

        writer.submit("one");
        firstStarted.await();
        writer.submit("two");
        releaseFirst.countDown();
        writer.close();

        assertEquals("two", written.get(written.size() - 1));
    }

    @Test
    void closeDrainsTheLastSnapshot() {
        List<String> written = new ArrayList<>();
        KitRoomMetaWriter writer = new KitRoomMetaWriter(Logger.getLogger("test"), written::add);

        writer.submit("only");
        writer.close();

        assertTrue(written.contains("only"));
    }

    @Test
    void submissionAfterCloseWritesInline() {
        List<String> written = new ArrayList<>();
        KitRoomMetaWriter writer = new KitRoomMetaWriter(Logger.getLogger("test"), written::add);
        writer.close();

        writer.submit("late");

        assertEquals(List.of("late"), written);
    }
}
