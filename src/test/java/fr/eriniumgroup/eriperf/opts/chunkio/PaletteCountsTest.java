package fr.eriniumgroup.eriperf.opts.chunkio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.util.SimpleBitStorage;
import org.junit.jupiter.api.Test;

class PaletteCountsTest {
    @Test
    void countsWhatTheGameCountsOneEntryAtATime() {
        Random random = new Random(42);
        for (int bits = 1; bits <= 8; bits++) {
            SimpleBitStorage storage = new SimpleBitStorage(bits, 4096);
            for (int i = 0; i < 4096; i++) {
                storage.set(i, random.nextInt(1 << bits));
            }
            Int2IntOpenHashMap game = new Int2IntOpenHashMap();
            storage.getAll(id -> game.addTo(id, 1));
            Int2IntOpenHashMap ours = new Int2IntOpenHashMap();

            assertTrue(PaletteCounts.addTo(storage, ours));
            assertEquals(game, ours, "bits " + bits);
        }
    }

    @Test
    void anIdThatNoEntryHoldsIsNotAdded() {
        SimpleBitStorage storage = new SimpleBitStorage(4, 4096);
        storage.set(7, 3);
        Int2IntOpenHashMap counts = new Int2IntOpenHashMap();

        PaletteCounts.addTo(storage, counts);

        assertEquals(2, counts.size());
        assertEquals(4095, counts.get(0));
        assertEquals(1, counts.get(3));
    }

    @Test
    void theLargePaletteOfAllStatesIsLeftToTheGame() {
        Int2IntOpenHashMap counts = new Int2IntOpenHashMap();

        assertFalse(PaletteCounts.addTo(new SimpleBitStorage(15, 4096), counts));
        assertTrue(counts.isEmpty());
    }
}
