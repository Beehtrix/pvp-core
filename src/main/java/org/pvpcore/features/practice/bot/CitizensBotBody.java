package org.pvpcore.features.practice.bot;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/**
 * {@link PracticeBotBody} over a Citizens PLAYER NPC (a real ServerPlayer).
 * Only loaded behind {@link CitizensGate} once Citizens is eligible.
 */
public final class CitizensBotBody implements PracticeBotBody {

    private final NPC npc;
    private final LivingEntity entity;
    private final Plugin plugin;

    public CitizensBotBody(NPC npc, LivingEntity entity, Plugin plugin) {
        this.npc = npc;
        this.entity = entity;
        this.plugin = plugin;
    }

    @Override public LivingEntity entity() { return entity; }
    @Override public int entityId() { return entity.getEntityId(); }
    @Override public UUID entityUuid() { return entity.getUniqueId(); }
    @Override public Location location() { return entity.getLocation(); }
    @Override public boolean isValid() { return entity.isValid() && (npc == null || npc.isSpawned()); }
    @Override public EntityEquipment equipment() { return entity.getEquipment(); }
    @Override public double health() { return entity.getHealth(); }
    @Override public void setHealth(double health) { entity.setHealth(health); }
    @Override public double maxHealth() { return entity.getMaxHealth(); }
    @Override public AttributeInstance attribute(Attribute attribute) { return entity.getAttribute(attribute); }

    @Override
    public void lookAt(Location target) {
        if (npc != null && target != null) {
            npc.faceLocation(target);
        }
    }

    @Override public void startUsing(EquipmentSlot slot) { entity.startUsingItem(slot); }
    @Override public void stopUsing() { entity.clearActiveItem(); }

    @Override
    public void hideFrom(Player viewer) {
        if (plugin != null && viewer != null) {
            viewer.hideEntity(plugin, entity);
        }
    }

    @Override
    public void showTo(Player viewer) {
        if (plugin != null && viewer != null) {
            viewer.showEntity(plugin, entity);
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
