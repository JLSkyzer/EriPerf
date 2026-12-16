package fr.eriniumgroup.eriperf;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MixinPluginTest {
    @Test
    void onlyTheStepTimingMixinFollowsTheCounters() {
        assertTrue(MixinPlugin.needsCounters("fr.eriniumgroup.eriperf.mixin.base.MixinChunkStatus"));
        // Same short name, other module: switching the counters off must not drop the range fix.
        assertFalse(MixinPlugin.needsCounters("fr.eriniumgroup.eriperf.mixin.fixesworldgenvanillabugs.MixinChunkStatus"));
    }
}
