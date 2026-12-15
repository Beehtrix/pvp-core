package org.pvpcore.features.practice.bot;

/** Relay seam for the bot hurt animation; implemented over PacketEvents when available. */
@FunctionalInterface
public interface HurtFlashSink {
    void flash(PracticeBot bot, float yaw);
}
