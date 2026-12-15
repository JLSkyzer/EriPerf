/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.allocs;

import java.util.BitSet;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

/** One {@link BitSet} per size and per thread, for code that fills it and drops it within one call. */
public final class BitSetCache {
    private static final ThreadLocal<Int2ObjectOpenHashMap<BitSet>> BY_SIZE =
            ThreadLocal.withInitial(Int2ObjectOpenHashMap::new);

    private BitSetCache() {
    }

    /** The thread's {@code BitSet} of {@code bits} bits, with every bit cleared. */
    public static BitSet getCleared(int bits) {
        BitSet bitSet = BY_SIZE.get().computeIfAbsent(bits, BitSet::new);
        bitSet.clear();
        return bitSet;
    }
}
