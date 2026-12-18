package org.pvpcore.features.practice.bot;

/**
 * Pure backend decision; runs before any NMS-backed bridge class is loaded.
 * The gate has already decided eligibility (version range + handle table);
 * this only turns the request and that eligibility into a backend.
 */
public final class BotBackendSelector {

    public record Decision(BotBackend backend, String reason) { }

    private BotBackendSelector() {
    }

    public static Decision decide(BotBackend requested, String serverVersion,
                                  boolean playerBackendEligible, String unavailableDetail) {
        if (requested == BotBackend.MANNEQUIN) {
            return new Decision(BotBackend.MANNEQUIN, "Mannequin requested");
        }
        if (!playerBackendEligible) {
            String detail = unavailableDetail == null || unavailableDetail.isBlank()
                    ? "ServerPlayer backend unavailable on " + serverVersion
                    : unavailableDetail;
            return new Decision(BotBackend.MANNEQUIN, detail);
        }
        return new Decision(BotBackend.SERVERPLAYER, "ServerPlayer backend is available");
    }
}
