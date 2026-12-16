/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.math;

import com.mojang.math.Transformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The transformation takes itself apart once, in its constructor, not at its first use from whichever thread. */
@Mixin(Transformation.class)
public abstract class MixinTransformation {
    @Shadow
    protected abstract void ensureDecomposed();

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void eriperf$decomposeEarly(CallbackInfo ci) {
        this.ensureDecomposed();
    }
}
