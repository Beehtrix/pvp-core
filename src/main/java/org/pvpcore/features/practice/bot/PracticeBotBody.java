package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

/** Per-backend entity seam for a practice bot. Server thread only. */
public interface PracticeBotBody {
    LivingEntity entity();
    int entityId();
    UUID entityUuid();
    Location location();
    boolean isValid();
    EntityEquipment equipment();
    double health();
    void setHealth(double health);
    double maxHealth();
    AttributeInstance attribute(Attribute attribute);
    void lookAt(Location target);
    void startUsing(EquipmentSlot slot);
    void stopUsing();
    void hideFrom(Player viewer);
    void showTo(Player viewer);
    void remove();

    /**
     * Advance backend-owned per-tick state (real player tick). No-op for
     * bodies without their own tick loop. Server thread only.
     */
    default void tickBody() {
    }

    /** The entity has a shield as its active item. Shared default for both backends. */
    default boolean hasActiveShield() {
        LivingEntity entity = entity();
        return entity != null && entity.getActiveItem() != null
                && entity.getActiveItem().getType() == Material.SHIELD;
    }

    /**
     * Blocking once the shield use has run past the block-delay ticks:
     * elapsed = SHIELD_MAX_USE - remaining >= SHIELD_BLOCK_DELAY_TICKS.
     */
    default boolean isActivelyBlocking() {
        if (!hasActiveShield()) {
            return false;
        }
        LivingEntity entity = entity();
        int remaining;
        try {
            remaining = entity.getActiveItemRemainingTime();
        } catch (RuntimeException ignored) {
            return false;
        }
        long elapsed = PracticeBot.SHIELD_MAX_USE_TICKS - remaining;
        return elapsed >= PracticeBot.SHIELD_BLOCK_DELAY_TICKS;
    }

    /**
     * Pins vanilla natural regen off for backends that run a real player food
     * tick. No-op by default (Mannequin has no food tick). Applied every tick,
     * independent of the natural-regen setting: the plugin's own regen stays
     * the only heal source.
     */
    default void pinVanillaRegen() {
    }

    /**
     * Pins a player's vanilla natural regen off without starving it: regen
     * needs food >= 18 (and saturation for the fast path) while starvation only
     * starts at food 0, so food 17 with no saturation is safe.
     */
    static void pinFood(Player player) {
        player.setFoodLevel(17);
        player.setSaturation(0f);
    }
}
