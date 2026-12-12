package org.pvpcore.features.kits.data;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Single-threaded, latest-snapshot-wins writer for the {@code kitroom_meta.yml} sidecar.
 * Writes run in submission order on one thread, so a slow older write can never land after
 * a newer one.
 */
final class KitRoomMetaWriter implements AutoCloseable {

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Kits-meta-writer");
        thread.setDaemon(true);
        return thread;
    });
    private final Consumer<String> write;
    private final Logger logger;
    private final Object lock = new Object();
    private String pending;
    private boolean closed;

    KitRoomMetaWriter(Logger logger, Consumer<String> write) {
        this.logger = logger;
        this.write = write;
    }

    /** Coalesces to the newest snapshot: an unwritten older one is simply replaced. */
    void submit(String text) {
        synchronized (lock) {
            if (closed) {
                write.accept(text); // owning manager is gone; never drop the last snapshot
                return;
            }
            pending = text;
        }
        try {
            executor.execute(this::drain);
        } catch (RejectedExecutionException rejected) {
            write.accept(text);
        }
    }

    private void drain() {
        while (true) {
            String text;
            synchronized (lock) {
                text = pending;
                pending = null;
            }
            if (text == null) {
                return;
            }
            write.accept(text);
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                logger.severe("Kit room metadata writer did not terminate; the last snapshot may be lost");
                return; // never race a still-running writer
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.severe("Interrupted while waiting for the kit room metadata writer");
            return;
        }
        // Anything submitted after the last drain (or rejected after shutdown) is written now.
        drain();
    }
}
