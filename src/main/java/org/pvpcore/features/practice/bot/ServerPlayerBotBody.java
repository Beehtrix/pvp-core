package org.pvpcore.features.practice.bot;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.UUID;

/**
 * {@link PracticeBotBody} over a CraftPlayer backed by the internal
 * {@code ServerPlayer}. The Bukkit-facing surface is the {@link LivingEntity}
 * the CraftPlayer already is; every accessor tolerates a despawned body.
 *
 * <p>The body owns the manual tick: {@link #tickBody()} advances the real
 * player through {@link ServerPlayerAccess#doTick}, refreshes the equipment and
 * active-item state, and keeps vanilla regen pinned. It never drives the
 * connection tick.</p>
 *
 * <p>Server thread only.</p>
 */
public final class ServerPlayerBotBody implements PracticeBotBody {

    private final Object craftPlayer;
    // Held for the lifetime of the body so the transport pair stays reachable;
    // the bridge owns their teardown through the removal action.
    private final Object silentConnection;
    private final Object silentListener;
    private final ServerPlayerAccess access;
    private final Plugin plugin;
    private final Object chunkTicketHandle;
    private Runnable removalAction;
    private boolean chunkTicketReleased;
    private boolean dying;

    public ServerPlayerBotBody(Object craftPlayer, Object silentConnection, Object silentListener,
            ServerPlayerAccess access, Plugin plugin, Object chunkTicketHandle) {
        this.craftPlayer = craftPlayer;
        this.silentConnection = silentConnection;
        this.silentListener = silentListener;
        this.access = Objects.requireNonNull(access, "access");
        this.plugin = plugin;
        this.chunkTicketHandle = chunkTicketHandle;
    }

    @Override
    public LivingEntity entity() {
        return craftPlayer instanceof LivingEntity living ? living : null;
    }

    @Override
    public int entityId() {
        LivingEntity live = entity();
        return live == null ? -1 : live.getEntityId();
    }

    @Override
    public UUID entityUuid() {
        LivingEntity live = entity();
        return live == null ? null : live.getUniqueId();
    }

    @Override
    public Location location() {
        LivingEntity live = entity();
        return live == null ? null : live.getLocation();
    }

    /** False once the body is dying, even while the corpse entity still exists. */
    @Override
    public boolean isValid() {
        LivingEntity live = entity();
        return !dying && live != null && live.isValid();
    }

    @Override
    public EntityEquipment equipment() {
        LivingEntity live = entity();
        return live == null ? null : live.getEquipment();
    }

    @Override
    public double health() {
        LivingEntity live = entity();
        return live == null ? 0 : live.getHealth();
    }

    @Override
    public void setHealth(double health) {
        LivingEntity live = entity();
        if (live != null) {
            live.setHealth(health);
        }
    }

    @Override
    public double maxHealth() {
        LivingEntity live = entity();
        return live == null ? 0 : live.getMaxHealth();
    }

    @Override
    public AttributeInstance attribute(Attribute attribute) {
        LivingEntity live = entity();
        return live == null ? null : live.getAttribute(attribute);
    }

    @Override
    public void lookAt(Location target) {
        LivingEntity live = entity();
        if (live == null || target == null) {
            return;
        }
        Location from = live.getLocation();
        double dx = target.getX() - from.getX();
        double dy = target.getY() - from.getY();
        double dz = target.getZ() - from.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        live.setRotation(yaw, pitch);
    }

    @Override
    public void startUsing(EquipmentSlot slot) {
        LivingEntity live = entity();
        if (live != null && slot != null) {
            live.startUsingItem(slot);
        }
    }

    @Override
    public void stopUsing() {
        LivingEntity live = entity();
        if (live != null) {
            live.clearActiveItem();
        }
    }

    @Override
    public void pinVanillaRegen() {
        if (entity() instanceof Player player) {
            PracticeBotBody.pinFood(player);
        }
    }

    /** Advances the real player one tick, then refreshes equipment/active item. */
    @Override
    public void tickBody() {
        if (dying || !isValid()) {
            return;
        }
        Object serverPlayer = access.serverPlayerHandle(craftPlayer);
        access.doTick(serverPlayer);
        access.refreshEquipmentAndActiveItem(serverPlayer);
        pinVanillaRegen();
    }

    @Override
    public void hideFrom(Player viewer) {
        LivingEntity live = entity();
        if (plugin != null && viewer != null && live != null) {
            viewer.hideEntity(plugin, live);
        }
    }

    @Override
    public void showTo(Player viewer) {
        LivingEntity live = entity();
        if (plugin != null && viewer != null && live != null) {
            viewer.showEntity(plugin, live);
        }
    }

    /** Clears the active item, then runs the bridge-supplied removal (corpse delay lives there). */
    @Override
    public void remove() {
        LivingEntity live = entity();
        try {
            if (live != null) {
                live.clearActiveItem();
            }
        } catch (RuntimeException ignored) {
            // best-effort: the removal action below must still run
        } finally {
            Runnable action = removalAction;
            if (action != null) {
                action.run();
            }
        }
    }

    /** The bridge installs its corpse-aware removal here. */
    public void setRemovalAction(Runnable removalAction) {
        this.removalAction = removalAction;
    }

    /** Marks the body as dying: no more manual ticks, and {@link #isValid()} turns false. */
    public void markDying() {
        this.dying = true;
    }

    public boolean isDying() {
        return dying;
    }

    /** Releases the anchor chunk's plugin ticket once; later calls are no-ops. */
    public void releaseChunkTicket() {
        if (chunkTicketReleased) {
            return;
        }
        chunkTicketReleased = true;
        if (plugin != null && chunkTicketHandle instanceof Chunk chunk) {
            chunk.removePluginChunkTicket(plugin);
        }
    }
}
