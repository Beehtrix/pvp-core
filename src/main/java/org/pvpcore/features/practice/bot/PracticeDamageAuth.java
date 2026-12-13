package org.pvpcore.features.practice.bot;

import java.util.UUID;

/** Pure damage-attribution rule for mannequin bots; bounds checks are computed by the listener. */
public final class PracticeDamageAuth {

    private PracticeDamageAuth() {
    }

    /**
     * @param ownerId            session owner whose attributed damage is always allowed
     * @param attributedPlayerId direct damager if a player, else projectile shooter if a player, else null
     * @param explosiveInBounds  crystal/TNT-primed damager inside the session arena bounds
     * @param blockExplosionInBounds BLOCK_EXPLOSION cause with the victim inside the arena bounds
     */
    public static boolean isDamageAllowed(UUID ownerId, UUID attributedPlayerId,
                                          boolean explosiveInBounds, boolean blockExplosionInBounds) {
        return (ownerId != null && ownerId.equals(attributedPlayerId))
                || explosiveInBounds || blockExplosionInBounds;
    }
}
