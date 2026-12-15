package org.pvpcore.features.practice.bot;

import org.bukkit.entity.Player;
import org.pvpcore.features.practice.model.PracticeSession;

/** Spawn/remove/visibility/shield seam for a practice-bot backend. Server thread only. */
public interface PracticeBotBridge {
    boolean isAvailable();
    String unavailableDetail();
    PracticeBot spawn(PracticeSession session);
    void remove(PracticeBot bot);
    void setUsingShield(PracticeBot bot, boolean using);
    void nudgeActiveItem(PracticeBot bot);
    void hideBotFrom(PracticeBot bot, Player viewer);
    void showBotTo(PracticeBot bot, Player viewer);
}
