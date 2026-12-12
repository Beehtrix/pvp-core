package org.pvpcore.features.kits;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.util.logging.Logger;

/**
 * The one place a raw stored record becomes cached kit contents. Bukkit
 * {@link ItemStack} construction only happens here, and only on the server thread.
 */
final class KitPublish {

    private KitPublish() {
    }

    /**
     * Decodes and publishes one record if {@code captured} is still the current generation.
     * Corrupt data is logged and leaves any existing cached contents untouched.
     *
     * @throws IllegalStateException when called off the server thread
     */
    static void publish(KitCache cache, StorageGenerations generations, String id, String data,
                        int size, long captured, Logger logger) {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("Kit decoding must run on the server thread");
        }
        if (!generations.isCurrent(id, captured) || !KitRecordStore.isStoredData(data)) {
            return;
        }
        try {
            ItemStack[] decoded = KitRecordStore.decodeKit(data, size);
            if (decoded != null) {
                cache.cacheKit(id, decoded);
            }
        } catch (IOException e) {
            logger.warning("Cannot load kit " + id + ": " + e.getMessage());
        }
    }
}
