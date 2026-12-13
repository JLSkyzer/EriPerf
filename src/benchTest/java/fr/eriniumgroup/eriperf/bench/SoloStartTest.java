package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SoloStartTest {
    private static final int ABSENT = -1;

    @Test
    void waitsForThePlayer() {
        assertFalse(SoloStart.ready(10_000, ABSENT, 0));
    }

    @Test
    void waitsFiveSecondsAfterThePlayerJoins() {
        assertFalse(SoloStart.ready(599, 500, 0));
        assertTrue(SoloStart.ready(600, 500, 0));
    }

    @Test
    void waitsUntilNoChunkHasBecomeFullForFiveSeconds() {
        assertFalse(SoloStart.ready(399, 10, 300));
        assertTrue(SoloStart.ready(400, 10, 300));
    }

    @Test
    void startsAnywayWhenChunksNeverStopArriving() {
        assertFalse(SoloStart.ready(2399, 10, 2398));
        assertTrue(SoloStart.ready(2400, 10, 2399));
    }
}
