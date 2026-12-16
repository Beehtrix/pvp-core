package org.pvpcore.features.practice.bot;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LazyBotBridgeTest {

    /** Minimal fake counting one call per seam method. */
    private static final class CountingBridge implements PracticeBotBridge {
        final AtomicInteger available = new AtomicInteger();
        final AtomicInteger detail = new AtomicInteger();
        final AtomicInteger spawns = new AtomicInteger();
        final AtomicInteger removals = new AtomicInteger();
        final AtomicInteger shieldUses = new AtomicInteger();
        final AtomicInteger nudges = new AtomicInteger();
        final AtomicInteger hides = new AtomicInteger();
        final AtomicInteger shows = new AtomicInteger();
        final AtomicInteger corpseDelays = new AtomicInteger();
        long corpseDelay = 15;

        @Override public boolean isAvailable() { available.incrementAndGet(); return true; }
        @Override public String unavailableDetail() { detail.incrementAndGet(); return "fake"; }
        @Override public PracticeBot spawn(PracticeSession session) { spawns.incrementAndGet(); return null; }
        @Override public void remove(PracticeBot bot) { removals.incrementAndGet(); }
        @Override public void setUsingShield(PracticeBot bot, boolean using) { shieldUses.incrementAndGet(); }
        @Override public void nudgeActiveItem(PracticeBot bot) { nudges.incrementAndGet(); }
        @Override public void hideBotFrom(PracticeBot bot, Player viewer) { hides.incrementAndGet(); }
        @Override public void showBotTo(PracticeBot bot, Player viewer) { shows.incrementAndGet(); }
        @Override public long corpseDelayTicks(PracticeBot bot) { corpseDelays.incrementAndGet(); return corpseDelay; }
    }

    @Test
    void resolverRunsOnlyOnFirstUseAndTheResultIsCached() {
        AtomicInteger resolutions = new AtomicInteger();
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> {
            resolutions.incrementAndGet();
            return fake;
        });
        // Nothing resolves at construction: the gate runs at first use, after Citizens enables.
        assertEquals(0, resolutions.get());
        assertSame(fake, lazy.delegate());
        assertSame(fake, lazy.delegate());
        assertEquals(1, resolutions.get());
    }

    @Test
    void spawnsAfterTheFirstResolutionKeepTheSameBridge() {
        AtomicInteger resolutions = new AtomicInteger();
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> {
            resolutions.incrementAndGet();
            return fake;
        });
        lazy.spawn(null);
        lazy.spawn(null);
        assertEquals(2, fake.spawns.get());
        assertEquals(1, resolutions.get(), "a bot is never switched to another bridge mid-session");
    }

    @Test
    void failedResolutionIsRetriedInsteadOfCached() {
        AtomicInteger resolutions = new AtomicInteger();
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> {
            if (resolutions.incrementAndGet() == 1) {
                throw new NoSuchMethodError("old Citizens build");
            }
            return fake;
        });
        assertThrows(NoSuchMethodError.class, lazy::delegate);
        assertSame(fake, lazy.delegate());
        assertEquals(2, resolutions.get());
    }

    @Test
    void nullResolutionIsRetriedInsteadOfCached() {
        AtomicInteger calls = new AtomicInteger();
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> calls.incrementAndGet() == 1 ? null : fake);
        assertThrows(NullPointerException.class, lazy::delegate);
        assertSame(fake, lazy.delegate());
        assertEquals(2, calls.get());
    }

    @Test
    void everySeamMethodDelegates() {
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> fake);
        lazy.isAvailable();
        lazy.unavailableDetail();
        lazy.spawn(null);
        lazy.remove(null);
        lazy.setUsingShield(null, true);
        lazy.nudgeActiveItem(null);
        lazy.hideBotFrom(null, null);
        lazy.showBotTo(null, null);
        lazy.corpseDelayTicks(null);
        assertEquals(1, fake.available.get());
        assertEquals(1, fake.detail.get());
        assertEquals(1, fake.spawns.get());
        assertEquals(1, fake.removals.get());
        assertEquals(1, fake.shieldUses.get());
        assertEquals(1, fake.nudges.get());
        assertEquals(1, fake.hides.get());
        assertEquals(1, fake.shows.get());
        assertEquals(1, fake.corpseDelays.get());
    }

    @Test
    void corpseDelayAndShutdownDoNotResolveAnUnusedBackend() {
        AtomicInteger resolutions = new AtomicInteger();
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> {
            resolutions.incrementAndGet();
            return fake;
        });

        assertEquals(0, lazy.corpseDelayTicks(null), "unresolved backend keeps the interface default");
        lazy.shutdown();
        assertEquals(0, resolutions.get());
        assertEquals(0, fake.corpseDelays.get());
    }

    @Test
    void corpseDelayForwardsOnceResolved() {
        CountingBridge fake = new CountingBridge();
        LazyBotBridge lazy = new LazyBotBridge(() -> fake);
        lazy.delegate();

        assertEquals(fake.corpseDelay, lazy.corpseDelayTicks(null));
        assertEquals(1, fake.corpseDelays.get());
    }
}
