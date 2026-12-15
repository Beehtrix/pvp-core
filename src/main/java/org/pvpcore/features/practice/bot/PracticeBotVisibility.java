package org.pvpcore.features.practice.bot;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;

/** Owner-only visibility rule and viewer sync for practice bots. */
public final class PracticeBotVisibility {

    private PracticeBotVisibility() {
    }

    /** True when {@code viewerId} must not see a bot owned by {@code ownerId}. */
    public static boolean shouldHide(UUID ownerId, UUID viewerId) {
        return viewerId != null && !viewerId.equals(ownerId);
    }

    /** Shows the bot to its owner and hides it from every other online player. */
    public static void sync(PracticeBot bot) {
        if (bot == null || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (shouldHide(bot.ownerId(), viewer.getUniqueId())) {
                bot.body().hideFrom(viewer);
            } else {
                bot.body().showTo(viewer);
            }
        }
    }

    /** Hides a bot from a viewer; no-op for nulls, an invalid body, and the bot's owner. */
    public static void hideBotFrom(PracticeBot bot, Player viewer) {
        if (bot == null || viewer == null || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        if (!shouldHide(bot.ownerId(), viewer.getUniqueId())) {
            return;
        }
        bot.body().hideFrom(viewer);
    }

    /** Shows a bot to a viewer; no-op for nulls and an invalid body. */
    public static void showBotTo(PracticeBot bot, Player viewer) {
        if (bot == null || viewer == null || bot.body() == null || !bot.body().isValid()) {
            return;
        }
        bot.body().showTo(viewer);
    }
}
