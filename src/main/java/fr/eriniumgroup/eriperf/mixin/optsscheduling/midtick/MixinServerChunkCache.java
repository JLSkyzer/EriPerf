/*
 * Ported from C2ME (c2me-opts-scheduling, mid_tick_chunk_tasks.MixinServerChunkManager),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.midtick;

import fr.eriniumgroup.eriperf.opts.scheduling.ServerMidTickTask;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache {
    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V"))
    private void eriperf$betweenTwoChunks(CallbackInfo ci) {
        ((ServerMidTickTask) this.level.getServer()).eriperf$runChunkTaskMidTick(this.level);
    }
}
