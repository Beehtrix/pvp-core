package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Shared test body delegating to a mutable entity; {@link #rebind} simulates entity recreation. */
public final class RecordingBody implements PracticeBotBody {

    public LivingEntity current;
    public final Set<UUID> hidden = new HashSet<>();
    public final Set<UUID> shown = new HashSet<>();
    public Location lastLookAt;
    public boolean blocking;
    public EquipmentSlot lastUsed;
    public Boolean lastRegenPin;

    public RecordingBody(LivingEntity entity) {
        this.current = entity;
    }

    public void rebind(LivingEntity entity) {
        this.current = entity;
    }

    @Override public LivingEntity entity() { return current; }
    @Override public int entityId() { return current.getEntityId(); }
    @Override public UUID entityUuid() { return current.getUniqueId(); }
    @Override public Location location() { return current.getLocation(); }
    @Override public boolean isValid() { return current.isValid(); }
    @Override public EntityEquipment equipment() { return current.getEquipment(); }
    @Override public double health() { return current.getHealth(); }
    @Override public void setHealth(double health) { current.setHealth(health); }
    @Override public double maxHealth() { return current.getMaxHealth(); }
    @Override public AttributeInstance attribute(Attribute attribute) { return current.getAttribute(attribute); }
    @Override public void lookAt(Location target) { lastLookAt = target; }
    @Override public void startUsing(EquipmentSlot slot) { lastUsed = slot; }
    @Override public void stopUsing() { }
    @Override public boolean isActivelyBlocking() { return blocking; }
    @Override public void hideFrom(Player viewer) { hidden.add(viewer.getUniqueId()); }
    @Override public void showTo(Player viewer) { shown.add(viewer.getUniqueId()); }
    @Override public void remove() { }
}
