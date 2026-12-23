/*
 * Ported from C2ME (c2me-opts-scheduling, enhanced_autosave.MixinWorldChunk),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.autosave.enhanced;

import fr.eriniumgroup.eriperf.opts.scheduling.ChangedChunks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class MixinLevelChunk {
    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;"
            + "Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V", at = @At("RETURN"))
    private void eriperf$noteTheNewChunk(CallbackInfo ci) {
        ChangedChunks.mark((LevelChunk) (Object) this);
    }

    /** Null means nothing changed. */
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void eriperf$noteTheBlock(CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != null) {
            ChangedChunks.mark((LevelChunk) (Object) this);
        }
    }
}
