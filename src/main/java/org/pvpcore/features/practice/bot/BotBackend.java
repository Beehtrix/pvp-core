package org.pvpcore.features.practice.bot;

import java.util.Locale;

/** Configured bot body backend (`bot-defaults.bot-backend`). */
public enum BotBackend {
    AUTO, SERVERPLAYER, MANNEQUIN;

    /**
     * Parses the configured value. The legacy {@code citizens} value is the
     * {@link #SERVERPLAYER} alias; unknown values fall back.
     */
    public static BotBackend parse(String raw, BotBackend fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String value = raw.trim();
        if (value.equalsIgnoreCase("citizens")) {
            return SERVERPLAYER;
        }
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }
}
