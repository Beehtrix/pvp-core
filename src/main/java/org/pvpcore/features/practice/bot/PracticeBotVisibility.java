package org.pvpcore.features.practice.bot;

import java.util.UUID;

/** Pure owner-only visibility rule for practice bots. */
public final class PracticeBotVisibility {

    private PracticeBotVisibility() {
    }

    /** True when {@code viewerId} must not see a bot owned by {@code ownerId}. */
    public static boolean shouldHide(UUID ownerId, UUID viewerId) {
        return viewerId != null && !viewerId.equals(ownerId);
    }
}
