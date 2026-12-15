package fr.eriniumgroup.eriperf.opts.allocs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class BitSetCacheTest {
    @Test
    void givesBackTheSameBitSetOnceClearedForTheSameSize() {
        BitSet first = BitSetCache.getCleared(64);
        first.set(3);
        first.set(40);

        BitSet second = BitSetCache.getCleared(64);

        assertSame(first, second);
        assertTrue(second.isEmpty());
        assertEquals(64, second.size());
    }

    @Test
    void keepsOneBitSetPerSize() {
        BitSet small = BitSetCache.getCleared(8);
        BitSet large = BitSetCache.getCleared(4096);

        assertNotSame(small, large);
        assertSame(small, BitSetCache.getCleared(8));
        assertSame(large, BitSetCache.getCleared(4096));
    }

    @Test
    void neverSharesABitSetBetweenThreads() throws InterruptedException {
        BitSet mine = BitSetCache.getCleared(128);
        AtomicReference<BitSet> theirs = new AtomicReference<>();
        Thread other = new Thread(() -> theirs.set(BitSetCache.getCleared(128)));
        other.start();
        other.join();

        assertNotSame(mine, theirs.get());
    }
}
