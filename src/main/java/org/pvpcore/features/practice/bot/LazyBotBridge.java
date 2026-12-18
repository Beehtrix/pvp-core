package org.pvpcore.features.practice.bot;

import org.bukkit.entity.Player;
import org.pvpcore.features.practice.model.PracticeSession;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Defers the backend decision to first use, so the NMS resolver and the one
 * backend log line belong to the first actual bot. The first resolution is
 * cached for the module's lifetime: an existing bot is never switched to
 * another bridge ({@code /pvpcore reload} re-creates the module).
 */
public final class LazyBotBridge implements PracticeBotBridge {

    private final Supplier<PracticeBotBridge> resolver;
    private PracticeBotBridge delegate;

    public LazyBotBridge(Supplier<PracticeBotBridge> resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    /** Resolves once; a failed resolution (linkage error) is retried on the next use. */
    public synchronized PracticeBotBridge delegate() {
        if (delegate == null) {
            delegate = Objects.requireNonNull(resolver.get(), "resolved bridge");
        }
        return delegate;
    }

    @Override public boolean isAvailable() { return delegate().isAvailable(); }
    @Override public String unavailableDetail() { return delegate().unavailableDetail(); }
    @Override public PracticeBot spawn(PracticeSession session) { return delegate().spawn(session); }
    @Override public void remove(PracticeBot bot) { delegate().remove(bot); }
    @Override public void setUsingShield(PracticeBot bot, boolean using) { delegate().setUsingShield(bot, using); }
    @Override public void nudgeActiveItem(PracticeBot bot) { delegate().nudgeActiveItem(bot); }
    @Override public void hideBotFrom(PracticeBot bot, Player viewer) { delegate().hideBotFrom(bot, viewer); }
    @Override public void showBotTo(PracticeBot bot, Player viewer) { delegate().showBotTo(bot, viewer); }

    /** Forwards only when resolved: never instantiate a backend from a diagnostic/disable path. */
    @Override
    public long corpseDelayTicks(PracticeBot bot) {
        PracticeBotBridge local;
        synchronized (this) {
            local = delegate;
        }
        return local == null ? PracticeBotBridge.super.corpseDelayTicks(bot) : local.corpseDelayTicks(bot);
    }

    /**
     * Forwards teardown only when the backend was already resolved; disable must
     * never instantiate a bridge just to shut it down.
     */
    @Override
    public void shutdown() {
        PracticeBotBridge local;
        synchronized (this) {
            local = delegate;
        }
        if (local != null) {
            local.shutdown();
        }
    }
}
