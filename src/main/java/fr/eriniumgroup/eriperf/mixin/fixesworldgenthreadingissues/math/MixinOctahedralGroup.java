/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.math;

import com.mojang.math.OctahedralGroup;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The table that maps a direction is built when the group is made, not lazily by the first thread that asks. */
@Mixin(OctahedralGroup.class)
public abstract class MixinOctahedralGroup {
    @Shadow
    public abstract Direction rotate(Direction direction);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$buildTheMapping(CallbackInfo ci) {
        this.rotate(Direction.UP);
    }
}
