/*
 * Ported from C2ME (c2me-opts-math), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsmath;

import fr.eriniumgroup.eriperf.opts.math.NoiseMath;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ImprovedNoise.class, priority = 1090)
public abstract class MixinImprovedNoise {
    @Shadow
    @Final
    public double xo;
    @Shadow
    @Final
    public double yo;
    @Shadow
    @Final
    public double zo;
    @Shadow
    @Final
    private byte[] p;

    /**
     * @author ishland
     * @reason fewer type conversions, same bits
     */
    @Deprecated
    @Overwrite
    public double noise(double x, double y, double z, double yScale, double yMax) {
        return NoiseMath.noise(this.p, this.xo, this.yo, this.zo, x, y, z, yScale, yMax);
    }

    /**
     * @author ishland
     * @reason inlined gradients and interpolation, same bits
     */
    @Overwrite
    private double sampleAndLerp(int cellX, int cellY, int cellZ, double x, double y, double z, double fadeY) {
        return NoiseMath.sampleAndLerp(this.p, cellX, cellY, cellZ, x, y, z, fadeY);
    }
}
