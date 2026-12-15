package org.pvpcore.features.practice.bot;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeBotVisibilityTest {

    @Test
    void ownerSeesBotAndEveryOtherViewerDoesNot() {
        UUID owner = UUID.randomUUID();
        assertFalse(PracticeBotVisibility.shouldHide(owner, owner));
        assertTrue(PracticeBotVisibility.shouldHide(owner, UUID.randomUUID()));
        assertFalse(PracticeBotVisibility.shouldHide(owner, null));
    }

    @Test void syncShowsOwnerAndHidesEveryOtherViewer() {
        ServerMock server = MockBukkit.mock();
        try {
            Player owner = server.addPlayer(); Player other = server.addPlayer();
            RecordingBody body = new RecordingBody(owner);
            PracticeBot bot = new PracticeBot(UUID.randomUUID(), body, null);
            bot.setOwnerId(owner.getUniqueId());
            PracticeBotVisibility.sync(bot);
            assertTrue(body.shown.contains(owner.getUniqueId()));
            assertTrue(body.hidden.contains(other.getUniqueId()));
        } finally { MockBukkit.unmock(); }
    }

    @Test void unknownOwnerFailsClosed() {
        assertFalse(PracticeBotVisibility.shouldHide(null, null));
        assertTrue(PracticeBotVisibility.shouldHide(null, UUID.randomUUID()));
    }
}
