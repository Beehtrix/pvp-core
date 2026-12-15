package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Shared test body delegating to a mutable entity; {@link #rebind} simulates entity
 * recreation. Active-item state is simulated for the seam PracticeBot reads: a shield
 * use with an elapsed tick count that only the bridge's start/stop calls can change.
 */
public final class RecordingBody implements PracticeBotBody {

    public LivingEntity current;
    public final Set<UUID> hidden = new HashSet<>();
    public final Set<UUID> shown = new HashSet<>();
    public Location lastLookAt;
    public boolean activeItemIsShield;
    public int activeItemUsedTicks;
    public EquipmentSlot lastUsed;
    public int regenPins;
    public int tickBodyCalls;
    public boolean entityDespawned;
    public boolean dying;
    public boolean throwOnTickBody;

    public RecordingBody(LivingEntity entity) {
        this.current = entity;
    }

    /** Simulates entity recreation: the replacement entity carries no active item. */
    public void rebind(LivingEntity entity) {
        this.current = entity;
        activeItemIsShield = false;
        activeItemUsedTicks = 0;
    }

    @Override public LivingEntity entity() { return current; }
    @Override public int entityId() { return current.getEntityId(); }
    @Override public UUID entityUuid() { return entityDespawned ? null : current.getUniqueId(); }
    @Override public Location location() { return current.getLocation(); }
    @Override public boolean isValid() { return !dying && current.isValid(); }
    @Override public EntityEquipment equipment() { return current.getEquipment(); }
    @Override public double health() { return current.getHealth(); }
    @Override public void setHealth(double health) { current.setHealth(health); }
    @Override public double maxHealth() { return current.getMaxHealth(); }
    @Override public AttributeInstance attribute(Attribute attribute) { return current.getAttribute(attribute); }
    @Override public void lookAt(Location target) { lastLookAt = target; }

    /** Mirrors a real body: using the held item makes it the active item, from tick 0. */
    @Override
    public void startUsing(EquipmentSlot slot) {
        lastUsed = slot;
        ItemStack held = slot == null || equipment() == null ? null : equipment().getItem(slot);
        activeItemIsShield = held != null && held.getType() == Material.SHIELD;
        activeItemUsedTicks = 0;
    }

    @Override
    public void stopUsing() {
        activeItemIsShield = false;
        activeItemUsedTicks = 0;
    }

    @Override public void pinVanillaRegen() {
        regenPins++;
        if (current instanceof Player player) {
            PracticeBotBody.pinFood(player);
        }
    }

    @Override public boolean hasActiveShield() { return activeItemIsShield; }

    /** Same elapsed rule as the production default, driven by the simulated used ticks. */
    @Override
    public boolean isActivelyBlocking() {
        return activeItemIsShield && activeItemUsedTicks >= PracticeBot.SHIELD_BLOCK_DELAY_TICKS;
    }

    @Override public void hideFrom(Player viewer) { hidden.add(viewer.getUniqueId()); }
    @Override public void showTo(Player viewer) { shown.add(viewer.getUniqueId()); }
    @Override public void tickBody() {
        tickBodyCalls++;
        if (throwOnTickBody) {
            throw new IllegalStateException("simulated tick failure");
        }
    }
    @Override public void remove() { }
}
