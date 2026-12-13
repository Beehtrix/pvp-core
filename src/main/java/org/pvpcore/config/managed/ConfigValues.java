package org.pvpcore.config.managed;

import org.spongepowered.configurate.ConfigurationNode;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Typed, bounded readers. Missing key gives the fallback silently. Bad value gives a warning and the fallback. */
public final class ConfigValues {

    private ConfigValues() {
    }

    /** Dotted path such as "triggers.explosions". Returns null when the key is absent. */
    public static Object raw(ConfigurationNode root, String dottedPath) {
        return root.node((Object[]) dottedPath.split("\\.")).raw();
    }

    public static boolean bool(ConfigurationNode root, String path, boolean fallback, ConfigDiagnostics d) {
        Object raw = raw(root, path);
        if (raw == null) {
            return fallback;
        }
        if (raw instanceof Boolean value) {
            return value;
        }
        d.warn(path, "must be true or false, got " + describe(raw) + "; using the default " + fallback);
        return fallback;
    }

    /** Whole number in 1..max. Fractions, zero, negatives and overflow fall back. */
    public static long boundedLong(ConfigurationNode root, String path, long fallback, long max, ConfigDiagnostics d) {
        Object raw = raw(root, path);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number)) {
            d.warn(path, "must be a number, got " + describe(raw) + "; using the default " + fallback);
            return fallback;
        }
        double asDouble = number.doubleValue();
        if (!Double.isFinite(asDouble) || asDouble != Math.rint(asDouble)) {
            d.warn(path, "must be a whole number, got " + describe(raw) + "; using the default " + fallback);
            return fallback;
        }
        long value = number.longValue();
        if (value <= 0L || value > max) {
            d.warn(path, "must be between 1 and " + max + ", got " + value + "; using the default " + fallback);
            return fallback;
        }
        return value;
    }

    /** Finite number in (0, max]. NaN and infinities fall back. */
    public static double boundedDouble(ConfigurationNode root, String path, double fallback, double max, ConfigDiagnostics d) {
        Object raw = raw(root, path);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number)) {
            d.warn(path, "must be a number, got " + describe(raw) + "; using the default " + fallback);
            return fallback;
        }
        double value = number.doubleValue();
        if (!Double.isFinite(value) || value <= 0.0D || value > max) {
            d.warn(path, "must be between 0 (exclusive) and " + max + ", got " + value
                    + "; using the default " + fallback);
            return fallback;
        }
        return value;
    }

    /** Whole number >= min. Fractions and wrong types fall back; values below min clamp to min. */
    public static int intAtLeast(ConfigurationNode root, String path, int fallback, int min, ConfigDiagnostics d) {
        Object raw = raw(root, path);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number number)) {
            d.warn(path, "must be a whole number, got " + describe(raw) + "; using " + fallback);
            return fallback;
        }
        double asDouble = number.doubleValue();
        if (!Double.isFinite(asDouble) || asDouble != Math.rint(asDouble)) {
            d.warn(path, "must be a whole number, got " + describe(raw) + "; using " + fallback);
            return fallback;
        }
        long value = number.longValue();
        if (value < min) {
            d.warn(path, "must be at least " + min + ", got " + value + "; using " + min);
            return min;
        }
        if (value > Integer.MAX_VALUE) {
            d.warn(path, "is too large, got " + value + "; using " + Integer.MAX_VALUE);
            return Integer.MAX_VALUE;
        }
        return (int) value;
    }

    /** Case-insensitive enum by name. "-" is accepted in place of "_". */
    public static <E extends Enum<E>> E enumValue(ConfigurationNode root, String path, Class<E> type,
                                                  E fallback, ConfigDiagnostics d) {
        Object raw = raw(root, path);
        String options = Arrays.stream(type.getEnumConstants())
                .map(e -> e.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(", "));
        String fallbackName = fallback.name().toLowerCase(Locale.ROOT);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof String text)) {
            d.warn(path, "must be a string (" + options + "), got " + describe(raw)
                    + "; using the default " + fallbackName);
            return fallback;
        }
        try {
            return Enum.valueOf(type, text.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException unknown) {
            d.warn(path, "must be one of " + options + " (got '" + text + "'); using the default " + fallbackName);
            return fallback;
        }
    }

    static String describe(Object raw) {
        return raw.getClass().getSimpleName() + "(" + raw + ")";
    }
}
