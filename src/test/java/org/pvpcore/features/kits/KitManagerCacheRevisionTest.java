package org.pvpcore.features.kits;

import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wiring between a queued storage write and the revision-aware cache. */
class KitManagerCacheRevisionTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private static ItemStack[] contents(int length) {
        return new ItemStack[length];
    }

    @Test
    void successCommitsTheMutationContents() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", contents(1));
        KitCache.Mutation mutation = cache.beginMutation("k", contents(3));
        CompletableFuture<Void> write = new CompletableFuture<>();

        KitManager.trackWrite(cache, mutation, write, () -> { });
        write.complete(null);

        assertEquals(3, cache.getRaw("k").length);
    }

    @Test
    void failureOnKnownBaselineRestoresWithoutReload() {
        KitCache cache = new KitCache();
        cache.cacheKit("k", contents(2));
        KitCache.Mutation mutation = cache.beginMutation("k", contents(4));
        CompletableFuture<Void> write = new CompletableFuture<>();
        AtomicBoolean reloaded = new AtomicBoolean();

        KitManager.trackWrite(cache, mutation, write, () -> reloaded.set(true));
        write.completeExceptionally(new IllegalStateException("disk failed"));

        assertEquals(2, cache.getRaw("k").length);
        assertTrue(!reloaded.get());
    }

    @Test
    void failureOnUnknownBaselineDropsTheEntryAndAsksForReload() {
        KitCache cache = new KitCache();
        KitCache.Mutation mutation = cache.beginMutation("k", contents(4));
        CompletableFuture<Void> write = new CompletableFuture<>();
        AtomicBoolean reloaded = new AtomicBoolean();

        KitManager.trackWrite(cache, mutation, write, () -> reloaded.set(true));
        write.completeExceptionally(new IllegalStateException("disk failed"));

        assertNull(cache.getRaw("k"));
        assertTrue(reloaded.get());
    }
}
