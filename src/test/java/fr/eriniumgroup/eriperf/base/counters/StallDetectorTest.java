package fr.eriniumgroup.eriperf.base.counters;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StallDetectorTest {
    private final StallDetector detector = new StallDetector(30);

    @Test
    void reportsOnceWhenStepsRunAndNoneFinishes() {
        assertFalse(detector.check(0, 2, 5, false));
        assertFalse(detector.check(29, 2, 5, false));
        assertTrue(detector.check(30, 2, 5, false));
        assertFalse(detector.check(31, 2, 5, false));
        assertFalse(detector.check(500, 3, 5, false));
    }

    @Test
    void progressRestartsTheDelayAndReArms() {
        assertFalse(detector.check(0, 1, 0, false));
        assertFalse(detector.check(20, 1, 1, false));
        assertFalse(detector.check(49, 1, 1, false));
        assertTrue(detector.check(50, 1, 1, false));
        assertFalse(detector.check(51, 1, 2, false));
        assertTrue(detector.check(81, 1, 2, false));
    }

    @Test
    void neverReportsWithNothingRunningOrWhilePaused() {
        assertFalse(detector.check(0, 0, 0, false));
        assertFalse(detector.check(100, 0, 0, false));
        assertFalse(detector.check(101, 1, 0, true));
        assertFalse(detector.check(400, 1, 0, true));
        // La pause finie, le délai repart de zéro.
        assertFalse(detector.check(401, 1, 0, false));
        assertFalse(detector.check(429, 1, 0, false));
        assertTrue(detector.check(431, 1, 0, false));
    }
}
