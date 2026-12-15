/*
 * Ported from C2ME (c2me-opts-math), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsmath;

import fr.eriniumgroup.eriperf.opts.math.NoiseMath;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PerlinNoise.class)
public class MixinPerlinNoise {
    @Shadow
    @Final
    private ImprovedNoise[] noiseLevels;
    @Shadow
    @Final
    private DoubleList amplitudes;
    @Shadow
    @Final
    private double lowestFreqValueFactor;
    @Shadow
    @Final
    private double lowestFreqInputFactor;

    @Unique
    private double[] eriperf$amplitudes;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$copyAmplitudes(CallbackInfo info) {
        this.eriperf$amplitudes = this.amplitudes.toDoubleArray();
    }

    /**
     * @author ishland
     * @reason optimize the common case, same bits
     */
    @Overwrite
    public double getValue(double x, double y, double z) {
        return NoiseMath.perlin(this.noiseLevels, this.eriperf$amplitudes, this.lowestFreqInputFactor,
                this.lowestFreqValueFactor, x, y, z);
    }

    /**
     * @author ishland
     * @reason fewer type conversions, same bits
     */
    @Overwrite
    public static double wrap(double value) {
        return NoiseMath.wrap(value);
    }
}
