package org.pvpcore.features.practice.bot;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerHurtAnimation;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.pvpcore.features.practice.PracticeManager;
import org.pvpcore.features.practice.model.PracticeSession;

/**
 * PacketEvents hurt-animation relay: the Citizens NPC's own connection drops
 * the vanilla hurt packet, so re-send it to the bot's owner only. Only loaded
 * after {@code PacketEventsGate.ready()} (see PracticeModule wiring).
 */
public final class HurtFlashRelay implements HurtFlashSink {

    private final PracticeManager manager;

    private HurtFlashRelay(PracticeManager manager) {
        this.manager = manager;
    }

    public static HurtFlashRelay create(PracticeManager manager) {
        return manager == null ? null : new HurtFlashRelay(manager);
    }

    /** @return true only after the hurt-animation packet was sent to the owner */
    @Override
    public boolean flash(PracticeBot bot, float yaw) {
        try {
            if (bot == null) {
                return false;
            }
            PracticeSession session = manager.sessionOfBot(bot.uuid());
            if (session == null) {
                return false;
            }
            Player owner = Bukkit.getPlayer(session.ownerId());
            if (owner == null || !owner.isOnline()) {
                return false;
            }
            User user = PacketEvents.getAPI().getPlayerManager().getUser(owner);
            if (user == null) {
                return false;
            }
            user.sendPacketSilently(new WrapperPlayServerHurtAnimation(bot.entityId(), yaw));
            return true;
        } catch (Throwable ignored) {
            // A relay failure must never break damage handling.
            return false;
        }
    }
}
