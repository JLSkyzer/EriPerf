package fr.eriniumgroup.eriperf.base.counters;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventRingTest {
    @Test
    void keepsTheLastEventsOldestFirstWithChunkAndThread() {
        EventRing ring = new EventRing(3);
        assertTrue(ring.snapshot().isEmpty());

        for (int i = 0; i < 5; i++) {
            ring.add("done noise", "minecraft:overworld", i, -i);
        }
        List<String> lines = ring.snapshot();

        assertEquals(3, lines.size());
        assertTrue(lines.get(0).contains("done noise") && lines.get(0).contains("[2, -2]"), lines.get(0));
        assertTrue(lines.get(2).contains("[4, -4]") && lines.get(2).contains("minecraft:overworld"), lines.get(2));
        assertTrue(lines.get(2).contains(Thread.currentThread().getName()), lines.get(2));
    }

    @Test
    void clearingEmptiesIt() {
        EventRing ring = new EventRing(16);
        ring.add("start noise", "d", 1, 2);

        ring.clear();

        assertTrue(ring.snapshot().isEmpty(), ring.snapshot().toString());
        ring.add("start light", "d", 3, 4);
        assertEquals(1, ring.snapshot().size());
    }
}
