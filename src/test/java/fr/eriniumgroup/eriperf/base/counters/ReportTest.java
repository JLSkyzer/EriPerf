package fr.eriniumgroup.eriperf.base.counters;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void saysRatesByOriginRewritesTickTimeAndEachStep() {
        ChunkCounters counters = new ChunkCounters();
        for (int i = 0; i < 50; i++) {
            counters.loaded(true, SECOND);
        }
        counters.loaded(false, SECOND);
        counters.saved(true);
        counters.saved(false);
        counters.tick(12_000_000);
        counters.stepFinished(counters.stepStarted("noise", "d", 0, 0, 0), 4_000_000);
        counters.stepStarted("light", "d", 0, 0, 0);

        String report = String.join("\n", Report.lines(counters, 2 * SECOND));

        assertTrue(report.contains("generated 50 (5.0/s)"), report);
        assertTrue(report.contains("from disk 1 (0.1/s)"), report);
        assertTrue(report.contains("saved 2, rewritten 1"), report);
        assertTrue(report.contains("running 1, finished 1"), report);
        assertTrue(report.contains("tick: mean 12.0 ms, max 12.0 ms"), report);
        assertTrue(report.contains("noise: 1, mean 4.00 ms, max 4.00 ms"), report);
    }

    @Test
    void namesTheRunningStepsWhenSomethingGoesWrong() {
        ChunkCounters counters = new ChunkCounters();
        counters.stepStarted("features", "minecraft:the_nether", 7, -9, SECOND);
        EventRing events = new EventRing(16);
        events.add("start features", "minecraft:the_nether", 7, -9);

        var lines = Report.trouble(counters, events, 4 * SECOND);

        assertEquals(4, lines.size(), lines.toString());
        assertTrue(lines.get(1).contains("features minecraft:the_nether [7, -9]") && lines.get(1).contains("3.0 s")
                && lines.get(1).contains(Thread.currentThread().getName()), lines.get(1));
        assertTrue(lines.get(3).contains("start features"), lines.get(3));
    }
}
