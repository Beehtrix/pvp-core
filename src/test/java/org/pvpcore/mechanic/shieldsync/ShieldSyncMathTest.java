package org.pvpcore.mechanic.shieldsync;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure math behind the shield lag compensation. */
class ShieldSyncMathTest {

    @Test
    void compensationMatchesTheDocumentedCalibration() {
        // compensationTicks receives the ping after the 25 ms safety margin.
        assertEquals(0, ShieldSyncMechanic.compensationTicks(75), "100 ms RTT -> 0 ticks");
        assertEquals(1, ShieldSyncMechanic.compensationTicks(125), "150 ms RTT -> 1 tick");
        assertEquals(0, ShieldSyncMechanic.compensationTicks(0));
        assertEquals(4, ShieldSyncMechanic.compensationTicks(400), "cap at 4 ticks");
    }

    @Test
    void pingWindowReportsTheMedianOfRecentSamples() {
        PingWindow window = new PingWindow();
        window.add(120);
        window.add(80);
        window.add(100);
        assertEquals(100, window.add(60), "median of 120, 80, 100, 60 is (80+100)/2 -> index 2 of sorted = 100");

        window.add(40);
        assertEquals(80, window.add(200), "a single outlier must not move the median");
    }
}
