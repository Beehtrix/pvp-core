package org.pvpcore.features.practice.bot;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/** {@link PracticeBotBody} over a Paper {@link Mannequin}; the 1.21.11 / Citizens-absent fallback. */
public final class MannequinBotBody implements PracticeBotBody {

    private final Mannequin mannequin;
    private final Plugin plugin;

    public MannequinBotBody(Mannequin mannequin, Plugin plugin) {
        this.mannequin = mannequin;
        this.plugin = plugin;
    }

    @Override public LivingEntity entity() { return mannequin; }
    @Override public int entityId() { return mannequin.getEntityId(); }
    @Override public UUID entityUuid() { return mannequin.getUniqueId(); }
    @Override public Location location() { return mannequin.getLocation(); }
    @Override public boolean isValid() { return mannequin.isValid(); }
    @Override public EntityEquipment equipment() { return mannequin.getEquipment(); }
    @Override public double health() { return mannequin.getHealth(); }
    @Override public void setHealth(double health) { mannequin.setHealth(health); }
    @Override public double maxHealth() { return mannequin.getMaxHealth(); }
    @Override public AttributeInstance attribute(Attribute attribute) { return mannequin.getAttribute(attribute); }
    @Override public void setRotation(float yaw, float pitch) { mannequin.setRotation(yaw, pitch); }

    @Override
    public void setHeadYaw(float yaw) {
        mannequin.setRotation(yaw, mannequin.getLocation().getPitch());
    }

    @Override
    public void lookAt(Location target) {
        if (target == null) {
            return;
        }
        Location from = mannequin.getLocation();
        double dx = target.getX() - from.getX();
        double dy = target.getY() - from.getY();
        double dz = target.getZ() - from.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        mannequin.setRotation(yaw, pitch);
    }

    @Override public void startUsing(EquipmentSlot slot) { mannequin.startUsingItem(slot); }
    @Override public void stopUsing() { mannequin.clearActiveItem(); }

    @Override
    public void hideFrom(Player viewer) {
        if (plugin != null && viewer != null) {
            viewer.hideEntity(plugin, mannequin);
        }
    }

    @Override
    public void showTo(Player viewer) {
        if (plugin != null && viewer != null) {
            viewer.showEntity(plugin, mannequin);
        }
    }

    @Override
    public void remove() {
        if (mannequin.isValid()) {
            mannequin.remove();
        }
    }
}
