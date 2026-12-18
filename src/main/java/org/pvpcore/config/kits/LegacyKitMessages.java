package org.pvpcore.config.kits;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.spongepowered.configurate.ConfigurationNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure extraction of the v1 move of legacy kit messages into messages.yml. The actual
 * two-file commit is the pre-step in {@link KitsConfigCodec#load}.
 */
public final class LegacyKitMessages {

    private static final List<String> ACTIONS = List.of("player-repaired", "player-healed",
            "player-opened-kit-room", "player-loaded-private-kit", "player-loaded-public-kit",
            "player-loaded-enderchest", "player-copied-kit", "player-copied-ec", "player-regeared");

    private LegacyKitMessages() {
    }

    /** The action keys whose legacy messages moved. */
    static List<String> actions() {
        return ACTIONS;
    }

    /** Entries to write into messages.yml, in the old order. Throws on values the old code rejected. */
    public static Map<String, Object> extract(ConfigurationNode legacy) throws IOException {
        Map<String, Object> messages = new LinkedHashMap<>();
        if (!legacy.node("prefix").virtual()) {
            messages.put("prefix", string(legacy, "prefix"));
        }
        for (String path : List.of("motd.message", "scheduled-broadcast.messages")) {
            ConfigurationNode node = at(legacy, path);
            if (node.virtual()) {
                continue;
            }
            Object value = node.raw();
            if (!(value instanceof List<?> list) || list.stream().anyMatch(
                    item -> !(item instanceof String || item instanceof Number || item instanceof Boolean))) {
                throw new IOException(path + " must be a list of message strings (use [] for none)");
            }
            List<String> strings = new ArrayList<>(list.size());
            for (Object item : list) {
                strings.add(String.valueOf(item));
            }
            messages.put(path, strings);
        }
        if (!legacy.node("disabled-command-message").virtual()) {
            String text = string(legacy, "disabled-command-message");
            net.kyori.adventure.text.Component component =
                    LegacyComponentSerializer.legacyAmpersand().deserialize(text);
            messages.put("error.disabled-in-world", MiniMessage.miniMessage().serialize(component));
        }
        for (String action : ACTIONS) {
            String key = "messages." + action + ".message";
            if (!at(legacy, key).virtual()) {
                messages.put("broadcast-messages." + action,
                        string(legacy, key).replace("%player%", "{player}").replace("%kitname%", "{kitname}"));
            }
        }
        return messages;
    }

    private static ConfigurationNode at(ConfigurationNode root, String dotted) {
        return root.node((Object[]) dotted.split("\\."));
    }

    private static String string(ConfigurationNode root, String path) throws IOException {
        Object value = at(root, path).raw();
        if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) {
            throw new IOException(path + " must be text (use \"\" for empty text)");
        }
        return String.valueOf(value);
    }
}
