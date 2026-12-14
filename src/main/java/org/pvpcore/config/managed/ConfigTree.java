package org.pvpcore.config.managed;

import org.spongepowered.configurate.ConfigurationNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Flattens a node tree into leaves keyed by dotted path. Leaves are scalars, lists of scalars,
 * or {@link EmptyMap} for an empty mapping. Numbers are normalised so that 2, 2.0 and a
 * re-parsed value compare equal.
 */
final class ConfigTree {

    static final String SEP = "\u0000";

    /** Marks an empty mapping such as {@code {}}. */
    enum EmptyMap { INSTANCE }

    private ConfigTree() {
    }

    static String join(List<String> path) {
        return String.join(SEP, path);
    }

    static List<String> split(String key) {
        return List.of(key.split(SEP, -1));
    }

    static Map<String, Object> leaves(ConfigurationNode root) {
        Map<String, Object> out = new LinkedHashMap<>();
        walk(root, new ArrayList<>(), out);
        return out;
    }

    private static void walk(ConfigurationNode node, List<String> path, Map<String, Object> out) {
        if (node.isMap()) {
            if (node.childrenMap().isEmpty()) {
                if (!path.isEmpty()) {
                    out.put(join(path), EmptyMap.INSTANCE);
                }
                return;
            }
            for (Map.Entry<Object, ? extends ConfigurationNode> child : node.childrenMap().entrySet()) {
                path.add(String.valueOf(child.getKey()));
                walk(child.getValue(), path, out);
                path.remove(path.size() - 1);
            }
            return;
        }
        if (node.isList()) {
            for (ConfigurationNode item : node.childrenList()) {
                if (item.isMap() || item.isList()) {
                    throw new YamlLines.Unsupported("lists of maps or nested lists are not supported at "
                            + join(path).replace(SEP, "."));
                }
            }
        }
        if (path.isEmpty()) {
            return;
        }
        Object raw = node.raw();
        if (raw != null) {
            out.put(join(path), normalize(raw));
        }
    }

    static Object normalize(Object raw) {
        if (raw instanceof Number number) {
            return Double.isFinite(number.doubleValue())
                    ? new BigDecimal(number.toString()).stripTrailingZeros()
                    : number;
        }
        if (raw instanceof List<?> items) {
            List<Object> out = new ArrayList<>(items.size());
            for (Object item : items) {
                if (item instanceof Map<?, ?> || item instanceof List<?>) {
                    throw new YamlLines.Unsupported("lists of maps or nested lists are not supported");
                }
                out.add(normalize(item));
            }
            return Collections.unmodifiableList(out);
        }
        return raw;
    }
}
