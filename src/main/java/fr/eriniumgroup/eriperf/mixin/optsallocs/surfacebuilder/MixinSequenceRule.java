/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.surfacebuilder;

import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$SequenceRule")
public class MixinSequenceRule {
    @Unique
    private SurfaceRules.SurfaceRule[] eriperf$rules;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$toArray(List<SurfaceRules.SurfaceRule> rules, CallbackInfo ci) {
        this.eriperf$rules = rules.toArray(SurfaceRules.SurfaceRule[]::new);
    }

    /**
     * @author ishland
     * @reason iterate an array, not an iterator
     */
    @Nullable
    @Overwrite
    public BlockState tryApply(int x, int y, int z) {
        for (SurfaceRules.SurfaceRule rule : this.eriperf$rules) {
            BlockState state = rule.tryApply(x, y, z);
            if (state != null) {
                return state;
            }
        }
        return null;
    }
}
