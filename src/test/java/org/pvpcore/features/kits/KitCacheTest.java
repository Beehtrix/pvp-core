package org.pvpcore.features.kits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class KitCacheTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    /** Regression for C2-09: async snapshot readers must not race public-kit writes. */
    @Test
    void publicKitListCanBeReadWhileAnotherThreadWrites() throws Exception {
        KitCache cache = new KitCache();
        for (int i = 0; i < 5000; i++) {
            cache.registerPublicKit(new PublicKit("kit-" + i, "Kit " + i, Material.DIAMOND_SWORD));
        }

        AtomicBoolean readerDone = new AtomicBoolean();
        CountDownLatch writerStarted = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread writer = new Thread(() -> {
            try {
                int i = 0;
                while (!readerDone.get()) {
                    PublicKit kit = new PublicKit("extra-" + i++, "Extra", Material.DIAMOND_SWORD);
                    cache.registerPublicKit(kit);
                    writerStarted.countDown();
                    cache.removePublicKit(kit);
                    Thread.yield();
                }
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        writer.start();
        writerStarted.await(5, TimeUnit.SECONDS);

        try {
            for (int i = 0; i < 100; i++) {
                assertDoesNotThrow(() -> {
                    List<PublicKit> snapshot = cache.getPublicKitList();
                    int count = 0;
                    for (PublicKit kit : snapshot) {
                        if (kit.id == null) {
                            throw new AssertionError("null kit id in snapshot");
                        }
                        count++;
                        if ((count & 0x3F) == 0) {
                            Thread.onSpinWait();
                        }
                    }
                }, "iterating the public-kit list during a concurrent write must not throw");
            }
        } finally {
            readerDone.set(true);
        }
        writer.join(10_000);
        assertNull(failure.get(), "writer thread failed: " + failure.get());
    }

    /** Regression for KIT2-2: reload must evict cached public-kit contents, not just the list. */
    @Test
    void clearPublicKitsRemovesCachedContents() {
        KitCache cache = new KitCache();
        Material icon = Material.DIAMOND_SWORD;
        cache.registerPublicKit(new PublicKit("alpha", "Alpha", icon));
        cache.cacheKit(org.pvpcore.util.kits.IDUtil.getPublicKitId("alpha"),
                new ItemStack[]{new ItemStack(icon)});

        assertTrue(
                cache.hasPublicKit("alpha"), "public kit contents should be cached before clear");

        cache.clearPublicKits();

        assertTrue(cache.getPublicKitList().isEmpty(),
                "public kit list should be empty after clear");
        assertFalse(cache.hasPublicKit("alpha"),
                "cached public-kit contents should be evicted on clear");
    }

    private static ItemStack[] kit(Material material) {
        return new ItemStack[]{new ItemStack(material)};
    }

    @Test
    void olderFailedSaveDoesNotRollBackNewerSuccessfulSave() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", kit(Material.STONE));
        KitCache.Mutation a = cache.beginMutation("k", kit(Material.DIRT));
        KitCache.Mutation b = cache.beginMutation("k", kit(Material.GOLD_INGOT));

        cache.mutationFailed(a);
        cache.mutationCommitted(b);

        assertEquals(Material.GOLD_INGOT, cache.getRaw("k")[0].getType());
    }

    @Test
    void olderSuccessfulSaveUpdatesCommittedWithoutReplacingNewerDesiredValue() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", kit(Material.STONE));
        KitCache.Mutation a = cache.beginMutation("k", kit(Material.DIRT));
        KitCache.Mutation b = cache.beginMutation("k", kit(Material.GOLD_INGOT));

        cache.mutationCommitted(a);
        assertEquals(Material.GOLD_INGOT, cache.getRaw("k")[0].getType(), "still shows the newer desired value");

        cache.mutationFailed(b);
        assertEquals(Material.DIRT, cache.getRaw("k")[0].getType(), "restores A's committed value, not STONE");
    }

    @Test
    void latestFailedSaveRestoresCommittedContents() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", kit(Material.STONE));
        KitCache.Mutation a = cache.beginMutation("k", kit(Material.DIRT));

        cache.mutationFailed(a);

        assertEquals(Material.STONE, cache.getRaw("k")[0].getType());
    }

    @Test
    void twoFailuresDoNotLeaveTheFirstOptimisticValue() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", kit(Material.STONE));
        KitCache.Mutation a = cache.beginMutation("k", kit(Material.DIRT));
        KitCache.Mutation b = cache.beginMutation("k", kit(Material.GOLD_INGOT));

        cache.mutationFailed(a);
        cache.mutationFailed(b);

        assertEquals(Material.STONE, cache.getRaw("k")[0].getType());
    }

    @Test
    void failedDeleteRestoresCommittedContents() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", kit(Material.STONE));
        KitCache.Mutation del = cache.beginMutation("k", null);

        cache.mutationFailed(del);

        assertEquals(Material.STONE, cache.getRaw("k")[0].getType());
    }

    @Test
    void unloadedEntryIsNotAKnownAbsence() {
        KitCache cache = new KitCache();
        assertFalse(cache.isKnown("never-loaded"));
    }

    @Test
    void failedSaveAgainstKnownAbsenceRestoresKnownAbsence() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", null);
        assertTrue(cache.isKnown("k"));
        assertFalse(cache.contains("k"));

        KitCache.Mutation mutation = cache.beginMutation("k", kit(Material.STONE));
        cache.mutationFailed(mutation);

        assertTrue(cache.isKnown("k"), "a known-absent baseline must not degrade to unknown");
        assertNull(cache.getRaw("k"));
    }

    @Test
    void peekPublicKitReturnsACopy() {
        KitCache cache = new KitCache();
        cache.cacheKit(org.pvpcore.util.kits.IDUtil.getPublicKitId("pk"), kit(Material.STONE));

        cache.peekPublicKit("pk")[0] = null;

        assertNotNull(cache.peekPublicKit("pk")[0]);
    }
}
