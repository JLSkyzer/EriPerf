package fr.eriniumgroup.eriperf.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class AppliedMixinsTest {
    private static final String PREFIX = "fr.eriniumgroup.eriperf.mixin.";

    @Test
    void reportsWhatWasAppliedAndWhatWasNotLoaded() {
        AppliedMixins mixins = new AppliedMixins();
        mixins.enabled(PREFIX + "optsmath.MixinImprovedNoise");
        mixins.enabled(PREFIX + "optsmath.MixinPerlinNoise");
        mixins.enabled(PREFIX + "optsallocs.MixinIdentifier");
        mixins.applied(PREFIX + "optsmath.MixinPerlinNoise");
        mixins.applied(PREFIX + "optsmath.MixinImprovedNoise");

        assertEquals(List.of(
                "mixins applied: 2 of 3 enabled (optsmath.MixinImprovedNoise, optsmath.MixinPerlinNoise)",
                "mixins whose target was never loaded: optsallocs.MixinIdentifier"), mixins.report());
    }

    @Test
    void saysNothingAboutMissingMixinsWhenAllAreApplied() {
        AppliedMixins mixins = new AppliedMixins();
        mixins.enabled(PREFIX + "base.MixinChunkStatus");
        mixins.applied(PREFIX + "base.MixinChunkStatus");

        assertEquals(List.of("mixins applied: 1 of 1 enabled (base.MixinChunkStatus)"), mixins.report());
    }
}
