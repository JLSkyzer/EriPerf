package fr.eriniumgroup.eriperf.fixes.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicReferenceArray;
import org.junit.jupiter.api.Test;

class ChestFlagsTest {
    @Test
    void startsWithFourFalseFlagsThatCanBeSet() {
        AtomicReferenceArray<Boolean> flags = ChestFlags.allFalse();
        assertEquals(4, flags.length());
        for (int i = 0; i < 4; i++) {
            assertFalse(flags.get(i));
        }
        flags.set(2, true);
        assertTrue(flags.get(2));
        assertFalse(flags.get(1));
    }
}
