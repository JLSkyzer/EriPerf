/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.notickvd;

import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A block changed in a chunk that does not tick is still told to the clients. */
@Mixin(value = Level.class, priority = 1101)
public abstract class MixinLevel {
    @ModifyArg(method = "markAndNotifyBlock", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/server/level/FullChunkStatus;isOrAfter(Lnet/minecraft/server/level/FullChunkStatus;)Z"))
    private FullChunkStatus eriperf$completeIsEnough(FullChunkStatus needed) {
        return needed.ordinal() > FullChunkStatus.FULL.ordinal() ? FullChunkStatus.FULL : needed;
    }
}
