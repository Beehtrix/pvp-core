package org.pvpcore.features.kits.data;

import org.bukkit.inventory.ItemStack;
import org.pvpcore.features.kits.KitContents;
import org.pvpcore.util.kits.Serializer;

/**
 * Classifies one stored Kit Room page. A corrupt page is never the same as a
 * missing or deleted one: the caller must preserve whatever is already loaded.
 */
final class KitRoomPages {

    sealed interface Result {
    }

    record Contents(ItemStack[] items) implements Result {
    }

    enum Missing implements Result {
        INSTANCE
    }

    enum Corrupt implements Result {
        INSTANCE
    }

    private KitRoomPages() {
    }

    static Result decode(String input) {
        if (input == null || KitRecordStoreMarker.DELETED.equals(input)) {
            return Missing.INSTANCE;
        }
        try {
            ItemStack[] page = Serializer.decodeItemArrayStrict(input, KitContents.ROOM_SIZE);
            if (page.length == 0) {
                return Missing.INSTANCE; // legacy "deleted" payload
            }
            return new Contents(page);
        } catch (Exception corrupt) {
            return Corrupt.INSTANCE;
        }
    }

    /** Keeps the tombstone marker in one place without widening KitRecordStore's API. */
    private static final class KitRecordStoreMarker {
        static final String DELETED = "!delete";
    }
}
