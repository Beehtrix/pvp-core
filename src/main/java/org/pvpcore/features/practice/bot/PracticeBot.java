package org.pvpcore.features.practice.bot;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.pvpcore.features.practice.gui.BotInventoryMapping;
import org.pvpcore.features.practice.model.BotSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Wrapper around a Paper {@link Mannequin}. Holds the disjoint reserve plus
 * tracked shield/regen/totem state. Server thread only.
 */
public final class PracticeBot {

    /** Vanilla block-delay ticks before a raised shield blocks (nudge value is 1). */
    public static final int SHIELD_BLOCK_DELAY_TICKS = 5;

    private final UUID uuid;
    private final int entityId;
    private final UUID entityUuid;
    private final Mannequin mannequin;
    private final Location spawnAnchor;
    private final AtomicBoolean respawning = new AtomicBoolean();
    private ItemStack[] reserve = new ItemStack[BotInventoryMapping.RESERVE_SLOTS];
    private MannequinBotBridge bridge;
    private BotSettings settings;
    private UUID ownerId;
    private Plugin plugin;
    private long shieldDisabledUntilTick;
    private long nextRegenTick;
    private long lastDamageMs;
    private long lastRegearMs;
    private long refillGeneration;
    private long shieldRaisedTick;
    private boolean shieldRaised;

    public PracticeBot(UUID uuid, int entityId, UUID entityUuid, Mannequin mannequin,
                       Location spawnAnchor) {
        this.uuid = uuid;
        this.entityId = entityId;
        this.entityUuid = entityUuid;
        this.mannequin = mannequin;
        this.spawnAnchor = spawnAnchor == null ? null : spawnAnchor.clone();
    }

    public UUID uuid() { return uuid; }

    /**
     * Stable identity for an owner's bot: the same owner/slot gets the same UUID
     * on every spawn, for GUI/session bookkeeping only.
     */
    public static UUID uuidFor(UUID ownerId, int gridSlot) {
        String seed = "practice:" + ownerId + ":" + gridSlot;
        return UUID.nameUUIDFromBytes(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public int entityId() { return entityId; }

    /** The mannequin's own UUID (random per spawn), captured at construction. */
    public UUID entityUuid() { return entityUuid; }

    public Mannequin mannequin() { return mannequin; }

    public Location spawnAnchor() { return spawnAnchor == null ? null : spawnAnchor.clone(); }

    public void setBridge(MannequinBotBridge bridge) { this.bridge = bridge; }

    public void setSettings(BotSettings settings) { this.settings = settings; }

    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }

    public void setPlugin(Plugin plugin) { this.plugin = plugin; }

    /** Defensive copy of the 35-slot reserve (equipment slots are never stored here). */
    public ItemStack[] reserve() {
        ItemStack[] copy = new ItemStack[reserve.length];
        for (int i = 0; i < reserve.length; i++) {
            copy[i] = reserve[i] == null ? null : reserve[i].clone();
        }
        return copy;
    }

    /** Splits a 41-slot kit template into the reserve plus mannequin equipment. */
    public void applyKit(ItemStack[] template41) {
        refillGeneration++;
        reserve = BotInventoryMapping.reserveOf(template41);
        if (mannequin != null) {
            BotInventoryMapping.applyToEquipment(mannequin.getEquipment(), template41);
        }
    }

    /** No-op: vanilla syncs equipment for a real mannequin. */
    public void refreshEquipment() {
    }

    /** Faces the nearest threat, keeps the shield up and runs the defensive behaviors. */
    public void tick() {
        if (mannequin == null || !mannequin.isValid()) {
            return;
        }
        faceNearestThreat();
        boolean desired = settings != null && settings.isAutoShield() && hasShield()
                && !isShieldStunned();
        setShieldRaised(desired);
        if (shieldRaised && bridge != null) {
            bridge.nudgeActiveItem(this);
        }
        if (settings != null) {
            applyRegen();
            applyKnockback();
            maybeRegear();
        }
    }

    private void faceNearestThreat() {
        Location botLocation = mannequin.getLocation();
        Player owner = ownerId == null ? null : Bukkit.getPlayer(ownerId);
        List<Location> explosives = new ArrayList<>();
        for (Entity entity : botLocation.getWorld().getNearbyEntities(botLocation, 6, 6, 6)) {
            if (entity instanceof EnderCrystal || entity instanceof TNTPrimed) {
                explosives.add(entity.getLocation());
            }
        }
        Location threat = BotFacing.nearestThreat(botLocation,
                owner == null ? null : owner.getLocation(), explosives, 6.0);
        if (threat != null) {
            double dx = threat.getX() - botLocation.getX();
            double dz = threat.getZ() - botLocation.getZ();
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            mannequin.setRotation(yaw, 0f);
            if (bridge != null) {
                bridge.setHeadRotation(this, yaw);
            }
        }
    }

    private void applyRegen() {
        long now = Bukkit.getCurrentTick();
        double maxHealth = mannequin.getMaxHealth();
        if (BotDecisions.regenDue(settings.isNaturalRegen(), mannequin.getHealth(),
                maxHealth, now, nextRegenTick)) {
            mannequin.setHealth(Math.min(maxHealth, mannequin.getHealth() + 1));
            nextRegenTick = now + BotDecisions.REGEN_PERIOD_TICKS;
        }
    }

    private void applyKnockback() {
        var attribute = mannequin.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (attribute != null) {
            attribute.setBaseValue(settings.isKnockbackEnabled() ? 0.0 : 1.0);
        }
    }

    private void maybeRegear() {
        long now = System.currentTimeMillis();
        if (now - lastRegearMs < 1000) {
            return;
        }
        if (BotDecisions.shouldRegear(settings.getRegearMode(), mannequin.getHealth(),
                settings.getRegearHealthThreshold(), now - lastDamageMs)) {
            applyKit(settings.kitContents());
            lastRegearMs = now;
        }
    }

    /** Records damage for the IDLE_3S regear timer. */
    public void onDamaged() {
        lastDamageMs = System.currentTimeMillis();
    }

    /** Refills the popped hand after a totem pop, delayed by the configured ping (at least 1 tick; see BotDecisions). */
    public void onTotemPop(EquipmentSlot hand) {
        if (settings == null || !settings.isAutoTotem()) {
            return;
        }
        int delay = (int) BotDecisions.totemRefillDelayTicks(settings.getPingMs());
        long capturedGeneration = refillGeneration;
        Plugin owner = plugin;
        if (owner != null) {
            Bukkit.getScheduler().runTaskLater(owner, () -> refillTotem(hand, capturedGeneration), delay);
        }
    }

    /**
     * Pulls one totem from the reserve into the popped hand. Vanilla already
     * consumed the popped totem from equipment, so this is the single decrement.
     */
    private boolean refillTotem(EquipmentSlot hand, long capturedGeneration) {
        if (mannequin == null || !mannequin.isValid() || hand == null) {
            return false;
        }
        var equipment = mannequin.getEquipment();
        if (equipment == null) {
            return false;
        }
        ItemStack held = equipment.getItem(hand);
        boolean handHasTotem = held != null && held.getType() == Material.TOTEM_OF_UNDYING;
        if (!BotDecisions.shouldRefillTotem(capturedGeneration, refillGeneration, handHasTotem)) {
            return false;
        }
        if (BotDecisions.takeTotemFromReserve(reserve) == BotDecisions.NO_TOTEM) {
            return false;
        }
        equipment.setItem(hand, new ItemStack(Material.TOTEM_OF_UNDYING, 1));
        return true;
    }

    /**
     * Raises/lowers the shield only on a state change; startUsingItem must not be
     * re-called while raised (it would restart the block-delay timer). The per-tick
     * nudge in {@link #tick()} keeps blocking engaged instead.
     */
    private void setShieldRaised(boolean desired) {
        if (desired == shieldRaised || bridge == null) {
            return;
        }
        shieldRaised = desired;
        if (desired) {
            shieldRaisedTick = Bukkit.getCurrentTick();
        }
        bridge.setUsingShield(this, desired);
    }

    /** Tracked raise state once the vanilla block delay elapses; {@code isBlocking()} does not exist at the 1.21.11 floor. */
    public boolean isBlockingTracked() {
        return shieldRaised && Bukkit.getCurrentTick() - shieldRaisedTick >= SHIELD_BLOCK_DELAY_TICKS;
    }

    /**
     * Called when an axe breaks the shield: lower it and start the configured
     * cooldown. A hit while already stunned never extends the expiry.
     */
    public void onShieldStunned() {
        long now = Bukkit.getCurrentTick();
        if (now < shieldDisabledUntilTick) {
            return;
        }
        setShieldRaised(false);
        double seconds = settings == null ? 0 : settings.getShieldCooldownSeconds();
        shieldDisabledUntilTick = BotDecisions.shieldDisabledUntilTick(now, seconds);
    }

    public boolean isShieldStunned() {
        return Bukkit.getCurrentTick() < shieldDisabledUntilTick;
    }

    public long shieldDisabledUntilTick() {
        return shieldDisabledUntilTick;
    }

    /** Atomic guard: a same-tick burst of lethal damage can never spawn duplicates. */
    public boolean beginRespawn() {
        return respawning.compareAndSet(false, true);
    }

    public void finishRespawn() {
        respawning.set(false);
    }

    private boolean hasShield() {
        if (mannequin == null || mannequin.getEquipment() == null) {
            return false;
        }
        var equipment = mannequin.getEquipment();
        ItemStack offhand = equipment.getItemInOffHand();
        ItemStack mainhand = equipment.getItemInMainHand();
        return (offhand != null && offhand.getType() == Material.SHIELD)
                || (mainhand != null && mainhand.getType() == Material.SHIELD);
    }

    public void destroy() {
        if (bridge != null) {
            bridge.remove(this);
        }
    }
}
