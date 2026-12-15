package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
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
    void setRotation(float yaw, float pitch);
    void setHeadYaw(float yaw);
    void lookAt(Location target);
    void startUsing(EquipmentSlot slot);
    void stopUsing();
    void hideFrom(Player viewer);
    void showTo(Player viewer);
    void remove();
}
