package org.pvpcore.util.kits;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IDUtilTest {

    private static final UUID ID = UUID.fromString("befc5d95-fd63-4cae-b0f5-7c2fb271c699");

    @Test
    void enderchestIdIsRecognizedOnlyByItsFullShape() {
        assertTrue(IDUtil.isEnderchestId(IDUtil.getECId(ID, 1)));
        assertFalse(IDUtil.isEnderchestId(IDUtil.getPlayerKitId(ID, 1)));
        assertFalse(IDUtil.isEnderchestId("garbageec1"));
        assertFalse(IDUtil.isEnderchestId(ID + "ec"));
        assertFalse(IDUtil.isEnderchestId(ID + "ec999"));
    }
}
