package fr.eriniumgroup.eriperf.optsworldgenvanilla;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

class SurfaceHeightsTest {
    /** As the game packs a column: ColumnPos.asLong. */
    private static long column(int x, int z) {
        return x & 0xFFFFFFFFL | (z & 0xFFFFFFFFL) << 32;
    }

    @Test
    void givesBackWhatWasPutForThatColumnOnly() {
        SurfaceHeights heights = new SurfaceHeights(-64, 384, 8);
        assertEquals(SurfaceHeights.MISSING, heights.get(column(0, 0)));

        heights.put(column(0, 0), 64);
        heights.put(column(-30_000_000, 29_999_996), -64);
        heights.put(column(4, -8), Integer.MAX_VALUE);

        assertEquals(64, heights.get(column(0, 0)));
        assertEquals(-64, heights.get(column(-30_000_000, 29_999_996)));
        assertEquals(Integer.MAX_VALUE, heights.get(column(4, -8)));
        assertEquals(SurfaceHeights.MISSING, heights.get(column(8, -8)));
    }

    /** Far more columns than it holds: a column that was pushed out is missing, never given another's height. */
    @Test
    void neverAnswersWithTheHeightOfAnotherColumn() {
        SurfaceHeights heights = new SurfaceHeights(-64, 384, 8);
        Map<Long, Integer> put = new HashMap<>();
        Random random = new Random(7);
        for (int i = 0; i < 400_000; i++) {
            long column = column(random.nextInt(-3000, 3000) * 4, random.nextInt(-3000, 3000) * 4);
            int height = put.computeIfAbsent(column, c -> random.nextInt(-64, 321));
            heights.put(column, height);
            assertEquals(height, heights.get(column));
        }
        int found = 0;
        for (Map.Entry<Long, Integer> entry : put.entrySet()) {
            int height = heights.get(entry.getKey());
            if (height != SurfaceHeights.MISSING) {
                assertEquals(entry.getValue(), height);
                found++;
            }
        }
        assertTrue(found > 0 && found < put.size());
    }

    @Test
    void servesOnlyTheNoiseSettingsItWasMadeFor() {
        SurfaceHeights heights = new SurfaceHeights(-64, 384, 8);

        assertTrue(heights.matches(-64, 384, 8));
        assertFalse(heights.matches(0, 384, 8));
        assertFalse(heights.matches(-64, 256, 8));
        assertFalse(heights.matches(-64, 384, 4));
    }
}
