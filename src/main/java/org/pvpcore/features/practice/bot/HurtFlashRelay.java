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

    @Override
    public void flash(PracticeBot bot, float yaw) {
        try {
            if (bot == null) {
                return;
            }
            PracticeSession session = manager.sessionOfBot(bot.uuid());
            if (session == null) {
                return;
            }
            Player owner = Bukkit.getPlayer(session.ownerId());
            if (owner == null || !owner.isOnline()) {
                return;
            }
            User user = PacketEvents.getAPI().getPlayerManager().getUser(owner);
            if (user != null) {
                user.sendPacketSilently(new WrapperPlayServerHurtAnimation(bot.entityId(), yaw));
            }
        } catch (Throwable ignored) {
            // A relay failure must never break damage handling.
        }
    }
}
