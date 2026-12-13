package org.pvpcore.features.kits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.pvpcore.util.kits.Serializer;

import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** One publication boundary for every stored kit record. */
class KitPublishTest {

    private final Logger logger = Logger.getLogger("test");

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void publishesDecodedKitOnThePrimaryThread() {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();
        String data = Serializer.itemStackArrayToBase64(new ItemStack[41]);

        KitPublish.publish(cache, generations, "k", data, 41, generations.get("k"), logger);

        assertNotNull(cache.getRaw("k"));
    }

    @Test
    void staleGenerationDiscardsTheSnapshot() {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();
        String data = Serializer.itemStackArrayToBase64(new ItemStack[41]);
        long captured = generations.get("k");
        generations.bump("k");

        KitPublish.publish(cache, generations, "k", data, 41, captured, logger);

        assertEquals(null, cache.getRaw("k"));
    }

    @Test
    void corruptDataPreservesExistingContents() {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();
        cache.cacheKit("k", new ItemStack[]{new ItemStack(Material.STONE)});
        String wrongSize = Serializer.itemStackArrayToBase64(new ItemStack[30]);

        KitPublish.publish(cache, generations, "k", wrongSize, 41, generations.get("k"), logger);

        assertEquals(Material.STONE, cache.getRaw("k")[0].getType());
    }

    @Test
    void garbageIsCorruptNotAbsent() {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();

        assertEquals(KitPublish.Outcome.CORRUPT, KitPublish.publish(
                cache, generations, "k", "!!!not-base64!!!", 41, generations.get("k"), logger));
    }

    @Test
    void tombstonesAndEmptyArraysAreAbsent() {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();
        String empty = Serializer.itemStackArrayToBase64(new ItemStack[0]);

        assertEquals(KitPublish.Outcome.ABSENT, KitPublish.publish(
                cache, generations, "k", "!delete", 41, generations.get("k"), logger));
        assertEquals(KitPublish.Outcome.ABSENT, KitPublish.publish(
                cache, generations, "k", empty, 41, generations.get("k"), logger));
    }

    @Test
    void publishingFromAWorkerThreadIsRejected() throws Exception {
        KitCache cache = new KitCache();
        StorageGenerations generations = new StorageGenerations();
        String data = Serializer.itemStackArrayToBase64(new ItemStack[41]);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread worker = new Thread(() -> {
            try {
                KitPublish.publish(cache, generations, "k", data, 41, generations.get("k"), logger);
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        worker.start();
        worker.join(5000);

        assertInstanceOf(IllegalStateException.class, failure.get());
    }
}
