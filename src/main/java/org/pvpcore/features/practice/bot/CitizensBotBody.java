package org.pvpcore.features.practice.bot;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/**
 * {@link PracticeBotBody} over a Citizens PLAYER NPC (a real ServerPlayer).
 * Only loaded behind {@link CitizensGate} once Citizens is eligible.
 * The entity is resolved per call via {@code npc.getEntity()} so a Citizens
 * entity recreation (respawn/chunk load) is followed transparently; every
 * accessor tolerates the despawned state (null entity).
 */
public final class CitizensBotBody implements PracticeBotBody {

    private final NPC npc;
    private final Plugin plugin;

    public CitizensBotBody(NPC npc, Plugin plugin) {
        this.npc = npc;
        this.plugin = plugin;
    }

    private LivingEntity live() {
        Entity entity = npc == null ? null : npc.getEntity();
        return entity instanceof LivingEntity living ? living : null;
    }

    @Override public LivingEntity entity() { return live(); }
    @Override public int entityId() { LivingEntity e = live(); return e == null ? -1 : e.getEntityId(); }
    @Override public UUID entityUuid() { LivingEntity e = live(); return e == null ? null : e.getUniqueId(); }
    @Override public Location location() {
        LivingEntity e = live();
        return e != null ? e.getLocation() : (npc == null ? null : npc.getStoredLocation());
    }
    @Override public boolean isValid() {
        LivingEntity e = live();
        return e != null && e.isValid() && (npc == null || npc.isSpawned());
    }
    @Override public EntityEquipment equipment() { LivingEntity e = live(); return e == null ? null : e.getEquipment(); }
    @Override public double health() { LivingEntity e = live(); return e == null ? 0 : e.getHealth(); }
    @Override public void setHealth(double health) { LivingEntity e = live(); if (e != null) e.setHealth(health); }
    @Override public double maxHealth() { LivingEntity e = live(); return e == null ? 0 : e.getMaxHealth(); }
    @Override public AttributeInstance attribute(Attribute attribute) { LivingEntity e = live(); return e == null ? null : e.getAttribute(attribute); }

    @Override
    public void lookAt(Location target) {
        if (npc != null && target != null) {
            npc.faceLocation(target);
        }
    }

    @Override public void startUsing(EquipmentSlot slot) { LivingEntity e = live(); if (e != null) e.startUsingItem(slot); }
    @Override public void stopUsing() { LivingEntity e = live(); if (e != null) e.clearActiveItem(); }

    @Override
    public void pinVanillaRegen(boolean naturalRegen) {
        LivingEntity entity = entity();
        if (!naturalRegen && entity instanceof Player player) {
            player.setFoodLevel(0);
            player.setSaturation(0f);
        }
    }

    @Override
    public void hideFrom(Player viewer) {
        LivingEntity e = live();
        if (plugin != null && viewer != null && e != null) {
            viewer.hideEntity(plugin, e);
        }
    }

    @Override
    public void showTo(Player viewer) {
        LivingEntity e = live();
        if (plugin != null && viewer != null && e != null) {
            viewer.showEntity(plugin, e);
        }
    }

    @Override
    public void remove() {
        LivingEntity live = entity();
        try {
            if (live != null) {
                live.clearActiveItem();
            }
        } catch (RuntimeException ignored) {
            // best-effort: the NPC destroy below must still run
        } finally {
            if (npc != null) {
                npc.destroy();
            }
        }
    }
}
