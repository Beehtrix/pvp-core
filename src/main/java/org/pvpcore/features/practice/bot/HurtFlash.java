package org.pvpcore.features.practice.bot;

import org.bukkit.Location;

/** Pure hurt-flash predicate, yaw and window for the bot hurt-animation relay. */
public final class HurtFlash {

    /** Vanilla hurt-cooldown ticks; a hit inside the window never re-flashes. */
    public static final int HURT_WINDOW_TICKS = 10;

    private HurtFlash() {
    }

    /** Flash only on uncancelled positive final damage (a fully blocked shield hit is 0). */
    public static boolean shouldFlash(boolean cancelled, double finalDamage) {
        return !cancelled && finalDamage > 0;
    }

    /** True when at least {@link #HURT_WINDOW_TICKS} ticks elapsed since the last flash. */
    public static boolean canFlash(long nowTick, long lastFlashTick) {
        return nowTick - lastFlashTick >= HURT_WINDOW_TICKS;
    }

    /**
     * Yaw relative to the bot's own yaw, matching vanilla's hurt direction:
     * {@code atan2(dz, dx)} degrees minus the entity yaw, wrapped to [-180, 180).
     * Source deltas are {@code source - bot} (LivingEntity.indicateDamage).
     */
    public static float yawFrom(Location bot, Location source) {
        if (bot == null || source == null || bot.getWorld() != source.getWorld()) {
            return 0f;
        }
        double dx = source.getX() - bot.getX();
        double dz = source.getZ() - bot.getZ();
        if (!Double.isFinite(dx) || !Double.isFinite(dz)) {
            return 0f;
        }
        double degrees = Math.toDegrees(Math.atan2(dz, dx)) - bot.getYaw();
        degrees = ((degrees + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
        return (float) degrees;
    }
}
