package org.pvpcore.features.practice.bot;

import java.util.Locale;

/** Configured bot body backend (`bot-defaults.bot-backend`). */
public enum BotBackend {
    AUTO, CITIZENS, MANNEQUIN;

    public static BotBackend parse(String raw, BotBackend fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
