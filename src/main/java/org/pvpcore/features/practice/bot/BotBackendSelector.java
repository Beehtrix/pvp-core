package org.pvpcore.features.practice.bot;

import org.pvpcore.util.VersionSupport;

/** Pure backend decision; runs before any Citizens bridge class is loaded. */
public final class BotBackendSelector {

    public record Decision(BotBackend backend, String reason) { }

    private BotBackendSelector() {
    }

    public static Decision decide(BotBackend requested, String serverVersion,
                                  boolean citizensPresent, boolean citizensEnabled) {
        if (requested == BotBackend.MANNEQUIN) {
            return new Decision(BotBackend.MANNEQUIN, "Mannequin requested");
        }
        if (!citizensPresent) {
            return new Decision(BotBackend.MANNEQUIN, "Citizens is not installed");
        }
        if (!citizensEnabled) {
            return new Decision(BotBackend.MANNEQUIN, "Citizens is installed but disabled");
        }
        if (!CitizensGate.supportsServer(serverVersion) || !VersionSupport.isSupported(serverVersion)) {
            return new Decision(BotBackend.MANNEQUIN,
                    "Citizens/server " + serverVersion + " outside supported range");
        }
        return new Decision(BotBackend.CITIZENS, "Citizens is installed and supported");
    }
}
