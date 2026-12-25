package fr.eriniumgroup.eriperf.opts.chunkio;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.util.BitStorage;

/**
 * How many times each palette entry of a chunk section is used. The game counts them in a hash map, one lookup for each
 * of the 4096 blocks of each section it reads back; an array does the same for the palettes of up to 256 entries.
 */
public final class PaletteCounts {
    private static final int LARGEST_BITS = 8;

    private PaletteCounts() {
    }

    /** Whether the counts were added: a wider storage, the palette of every state, is left to the game. */
    public static boolean addTo(BitStorage storage, Int2IntOpenHashMap counts) {
        int bits = storage.getBits();
        if (bits > LARGEST_BITS) {
            return false;
        }
        int[] seen = new int[1 << bits];
        storage.getAll(id -> seen[id]++);
        for (int id = 0; id < seen.length; id++) {
            if (seen[id] > 0) {
                counts.addTo(id, seen[id]);
            }
        }
        return true;
    }
}
