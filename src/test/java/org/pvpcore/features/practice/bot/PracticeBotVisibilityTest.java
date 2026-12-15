package org.pvpcore.features.practice.bot;

import org.junit.jupiter.api.Test;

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
}
