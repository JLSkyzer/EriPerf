package fr.eriniumgroup.eriperf.base;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LoadingPresetTest {
    @Test
    void theThreeChoicesAreTheMeasuredPaces() {
        assertEquals(0, LoadingPreset.FAST.chunksPerSecond());
        assertEquals(150, LoadingPreset.THROTTLED.chunksPerSecond());
        assertEquals(60, LoadingPreset.VERY_THROTTLED.chunksPerSecond());
    }

    @Test
    void aPaceSetByHandIsNoneOfThem() {
        assertEquals(LoadingPreset.THROTTLED, LoadingPreset.of(150));
        assertNull(LoadingPreset.of(151));
    }

    @Test
    void theCommandWordsAreTheNames() {
        assertEquals("very-throttled", LoadingPreset.VERY_THROTTLED.word());
        assertEquals("fast", LoadingPreset.FAST.word());
    }
}
