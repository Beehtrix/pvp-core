package org.pvpcore.features.practice.bot;

/** Relay seam for the bot hurt animation; implemented over PacketEvents when available. */
@FunctionalInterface
public interface HurtFlashSink {
    /** @return true when the hurt-animation packet was sent */
    boolean flash(PracticeBot bot, float yaw);
}
