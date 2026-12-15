package org.pvpcore.features.practice.model;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.pvpcore.features.practice.bot.PracticeBot;
import org.pvpcore.features.practice.bot.RespawnBreaker;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** One player's practice session: settings, arena slot, bot and block journal. */
public final class PracticeSession {

    private final UUID ownerId;
    private final BotSettings settings;
    private final Location returnLocation;
    private final Map<Long, BlockState> originalBlocks = new LinkedHashMap<>();
    private final int maxJournaledBlocks;
    private int gridSlot = -1;
    private Location arenaCenter;
    private final RespawnBreaker respawnBreaker = new RespawnBreaker();
    private volatile PracticeBot bot;
    private boolean journalFullWarned;

    public PracticeSession(UUID ownerId, BotSettings settings, Location returnLocation) {
        this(ownerId, settings, returnLocation, 65536);
    }

    public PracticeSession(UUID ownerId, BotSettings settings, Location returnLocation,
                           int maxJournaledBlocks) {
        this.ownerId = ownerId;
        this.settings = settings;
        this.returnLocation = returnLocation == null ? null : returnLocation.clone();
        this.maxJournaledBlocks = Math.max(1, maxJournaledBlocks);
    }

    public UUID ownerId() { return ownerId; }

    public BotSettings settings() { return settings; }

    public Location returnLocation() { return returnLocation == null ? null : returnLocation.clone(); }

    public int gridSlot() { return gridSlot; }
    public void setGridSlot(int gridSlot) { this.gridSlot = gridSlot; }

    public Location arenaCenter() { return arenaCenter == null ? null : arenaCenter.clone(); }
    public void setArenaCenter(Location arenaCenter) { this.arenaCenter = arenaCenter == null ? null : arenaCenter.clone(); }

    public RespawnBreaker respawnBreaker() { return respawnBreaker; }

    public PracticeBot bot() { return bot; }
    public void setBot(PracticeBot bot) { this.bot = bot; }

    /** Journals the block's previous state; the first recorded state wins.
     * @return false only when the journal is at capacity (null inputs are ignored, not a cap signal) */
    public boolean recordOriginalBlock(Block block, BlockState previous) {
        if (block == null || previous == null) {
            return true; // nothing to journal; reserve false for the cap so callers can warn reliably
        }
        long key = packBlockPos(block.getX(), block.getY(), block.getZ());
        if (originalBlocks.containsKey(key)) {
            return true;
        }
        if (originalBlocks.size() >= maxJournaledBlocks) {
            return false;
        }
        originalBlocks.put(key, previous);
        return true;
    }

    public boolean journalFullWarned() { return journalFullWarned; }
    public void setJournalFullWarned(boolean journalFullWarned) {
        this.journalFullWarned = journalFullWarned;
    }

    public Map<Long, BlockState> originalBlocks() {
        return Collections.unmodifiableMap(originalBlocks);
    }

    public void clearRecordedBlocks() {
        originalBlocks.clear();
        journalFullWarned = false;
    }

    public static long packBlockPos(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38)
                | ((long) (z & 0x3FFFFFF) << 12)
                | (y & 0xFFF);
    }

    public static int unpackX(long packed) {
        return (int) (packed >> 38);
    }

    public static int unpackY(long packed) {
        return (int) (packed << 52 >> 52);
    }

    public static int unpackZ(long packed) {
        return (int) (packed << 26 >> 38);
    }
}
