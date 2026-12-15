/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.noise;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.material.MaterialRuleList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MaterialRuleList.class)
public class MixinMaterialRuleList {
    @Unique
    private NoiseChunk.BlockStateFiller[] eriperf$fillers;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$toArray(List<NoiseChunk.BlockStateFiller> fillers, CallbackInfo ci) {
        this.eriperf$fillers = fillers.toArray(NoiseChunk.BlockStateFiller[]::new);
    }

    /**
     * @author ishland
     * @reason iterate an array, not an iterator
     */
    @Nullable
    @Overwrite
    public BlockState calculate(DensityFunction.FunctionContext context) {
        for (NoiseChunk.BlockStateFiller filler : this.eriperf$fillers) {
            BlockState state = filler.calculate(context);
            if (state != null) {
                return state;
            }
        }
        return null;
    }
}
