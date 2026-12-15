package org.pvpcore.config.kits;

import org.pvpcore.util.kits.LocationFeature;
import org.pvpcore.util.kits.LocationRules;
import org.spongepowered.configurate.ConfigurationNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable snapshot of kits/config.yml, produced by {@link KitsConfigCodec}.
 *
 * <p>The named settings every reader needs are typed fields. Everything else is read
 * through the flat accessors ({@link #bool}, {@link #integer}, {@link #longValue},
 * {@link #string}, {@link #stringList}, {@link #get}, {@link #keys}) whose semantics
 * match the old Bukkit config getters, so call-site defaults stay exactly as they were.
 * No Bukkit config object is retained.</p>
 */
public final class KitsSettings {

    /** One public kit declaration from {@code publickits.<id>}. */
    public record PublicKitEntry(String name, String icon) {
    }

    /** One {@code <world>} or {@code <world>:<region>} -> public kit mapping. */
    public record RekitEntry(LocationRules.Selector selector, String kitId) {
    }

    /** Ordered rekit mappings; region entries win over whole-world entries. */
    public static final class RekitMappings {

        private static final RekitMappings EMPTY = new RekitMappings(List.of());

        private final List<RekitEntry> entries;

        RekitMappings(List<RekitEntry> entries) {
            this.entries = List.copyOf(entries);
        }

        public static RekitMappings empty() {
            return EMPTY;
        }

        public List<RekitEntry> entries() {
            return entries;
        }

        /** Whether any entry for this world needs a WorldGuard region lookup. */
        public boolean hasRegionEntries(String world) {
            return entries.stream().anyMatch(entry -> entry.selector().region() != null
                    && entry.selector().inWorld(world));
        }

        /**
         * Region entries win over world-wide entries. {@code regionIdsByPriority} must be
         * ordered highest WorldGuard priority first; pass an empty list to skip region entries.
         *
         * @return the configured kit id, or null when no entry matches
         */
        public String resolve(String world, List<String> regionIdsByPriority) {
            if (world == null) {
                return null;
            }
            if (regionIdsByPriority != null) {
                for (String regionId : regionIdsByPriority) {
                    String kit = find(world, regionId);
                    if (kit != null) {
                        return kit;
                    }
                }
            }
            return find(world, null);
        }

        private String find(String world, String regionId) {
            for (RekitEntry entry : entries) {
                LocationRules.Selector selector = entry.selector();
                if (!selector.inWorld(world)) {
                    continue;
                }
                boolean regionMatches = regionId == null
                        ? selector.region() == null
                        : selector.region() != null && selector.region().equalsIgnoreCase(regionId);
                if (regionMatches) {
                    return entry.kitId();
                }
            }
            return null;
        }
    }

    private final Map<String, Object> leaves;
    private final Map<String, Set<String>> sections;
    private final boolean enabled;
    private final int maxKits;
    private final int kitRoomPages;
    private final ItemFilterRules.Settings itemFilter;
    private final Map<LocationFeature, LocationRules.Rule> locations;
    private final CustomizeRules customize;
    private final Map<String, PublicKitEntry> publicKits;
    private final RekitMappings rekitRespawn;
    private final RekitMappings rekitKill;

    KitsSettings(ConfigurationNode root, boolean enabled, int maxKits, int kitRoomPages,
                 ItemFilterRules.Settings itemFilter, Map<LocationFeature, LocationRules.Rule> locations,
                 CustomizeRules customize, Map<String, PublicKitEntry> publicKits,
                 RekitMappings rekitRespawn, RekitMappings rekitKill) {
        Map<String, Object> leafMap = new LinkedHashMap<>();
        Map<String, Set<String>> sectionMap = new LinkedHashMap<>();
        collect(root, new ArrayList<>(), leafMap, sectionMap);
        this.leaves = Collections.unmodifiableMap(leafMap);
        this.sections = Collections.unmodifiableMap(sectionMap);
        this.enabled = enabled;
        this.maxKits = maxKits;
        this.kitRoomPages = kitRoomPages;
        this.itemFilter = itemFilter;
        this.locations = locations;
        this.customize = customize;
        this.publicKits = Collections.unmodifiableMap(new LinkedHashMap<>(publicKits));
        this.rekitRespawn = rekitRespawn;
        this.rekitKill = rekitKill;
    }

    /** Flattens once so later reads are plain immutable-map lookups from any thread. */
    private static void collect(ConfigurationNode node, List<String> path,
                                Map<String, Object> leaves, Map<String, Set<String>> sections) {
        if (node.isMap()) {
            if (!path.isEmpty()) {
                Set<String> children = new LinkedHashSet<>();
                for (Object key : node.childrenMap().keySet()) {
                    children.add(String.valueOf(key));
                }
                sections.put(String.join(".", path), Collections.unmodifiableSet(children));
            }
            for (Map.Entry<Object, ? extends ConfigurationNode> child : node.childrenMap().entrySet()) {
                path.add(String.valueOf(child.getKey()));
                collect(child.getValue(), path, leaves, sections);
                path.remove(path.size() - 1);
            }
            return;
        }
        if (!path.isEmpty()) {
            Object raw = node.raw();
            if (raw != null) {
                leaves.put(String.join(".", path), raw);
            }
        }
    }

    // ------------------------------------------------------------------ typed settings

    /** The live kits master switch ({@code enabled}, default false). */
    public boolean enabled() {
        return enabled;
    }

    /** {@code kits.max-slots}, clamped to 1..99 (default 9). */
    public int maxKits() {
        return maxKits;
    }

    /** {@code kitroom.pages}, validated 1..99 (default 5). */
    public int kitRoomPages() {
        return kitRoomPages;
    }

    public ItemFilterRules.Settings itemFilter() {
        return itemFilter;
    }

    public Map<LocationFeature, LocationRules.Rule> locations() {
        return locations;
    }

    public CustomizeRules customize() {
        return customize;
    }

    /** Declared public kits, in file order. */
    public Map<String, PublicKitEntry> publicKits() {
        return publicKits;
    }

    public RekitMappings rekitRespawn() {
        return rekitRespawn;
    }

    public RekitMappings rekitKill() {
        return rekitKill;
    }

    // ------------------------------------------------------------------ flat accessors

    /** Raw value at a dotted path, or null. */
    public Object get(String path) {
        return leaves.get(path);
    }

    /** Same as the old Bukkit {@code contains}: the key holds a value. */
    public boolean contains(String path) {
        return leaves.containsKey(path);
    }

    /** Bukkit semantics: only a real boolean counts, anything else gives the fallback. */
    public boolean bool(String path, boolean fallback) {
        Object raw = get(path);
        return raw instanceof Boolean value ? value : fallback;
    }

    /** Bukkit semantics: any number is truncated, anything else gives the fallback. */
    public int integer(String path, int fallback) {
        Object raw = get(path);
        return raw instanceof Number number ? number.intValue() : fallback;
    }

    /** Bukkit semantics: any number is truncated, anything else gives the fallback. */
    public long longValue(String path, long fallback) {
        Object raw = get(path);
        return raw instanceof Number number ? number.longValue() : fallback;
    }

    /** Bukkit semantics: any present value is rendered with {@code toString}. */
    public String string(String path, String fallback) {
        Object raw = get(path);
        return raw != null ? String.valueOf(raw) : fallback;
    }

    /** Bukkit semantics: only text and primitive wrappers survive, anything else gives an empty list. */
    public List<String> stringList(String path) {
        Object raw = get(path);
        if (!(raw instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof String || isPrimitiveWrapper(item)) {
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    /** Child keys of a mapping at the path, in file order; empty for a leaf or missing path. */
    public Set<String> keys(String path) {
        return sections.getOrDefault(path, Set.of());
    }

    /** True when the path holds a mapping, even an empty one ({@code key: {}}). */
    public boolean isSection(String path) {
        return sections.containsKey(path);
    }

    private static boolean isPrimitiveWrapper(Object value) {
        return value instanceof Integer || value instanceof Boolean || value instanceof Character
                || value instanceof Byte || value instanceof Short || value instanceof Double
                || value instanceof Float || value instanceof Long;
    }

    @Override
    public String toString() {
        return "KitsSettings[enabled=" + enabled + ", maxKits=" + maxKits
                + ", kitRoomPages=" + kitRoomPages + ", publicKits=" + publicKits.keySet() + "]";
    }
}
