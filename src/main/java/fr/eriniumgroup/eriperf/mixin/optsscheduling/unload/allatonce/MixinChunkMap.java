/*
 * Ported from C2ME (c2me-opts-scheduling, fix_unload),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.unload.allatonce;

import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Queue;
import java.util.function.BooleanSupplier;

/**
 * Unloading is not spread over ticks: what nobody wants is let go of on the tick it is found. Off by default
 * ({@code optsscheduling.unloadAllAtOnce}): measured while a world was loading again, the slowest server ticks went
 * from 54 ms to 78 ms with it, at the same chunk rate (see docs/mesures.md).
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    @Shadow
    @Final
    private Queue<Runnable> unloadQueue;

    /** The game only forces the part of the queue beyond 2000: the whole of it is. */
    @Redirect(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;size()I"))
    private int eriperf$runTheWholeQueue(Queue<?> queue) {
        return queue == this.unloadQueue ? Integer.MAX_VALUE : queue.size();
    }

    @ModifyArg(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;processUnloads(Ljava/util/function/BooleanSupplier;)V"))
    private BooleanSupplier eriperf$unloadAll(BooleanSupplier haveTime) {
        return () -> true;
    }
}
