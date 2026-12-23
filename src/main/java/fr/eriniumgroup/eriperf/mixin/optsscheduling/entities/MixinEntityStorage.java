/*
 * Ported from C2ME (c2me-opts-scheduling, task_scheduling.MixinEntityChunkDataAccess),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.entities;

import fr.eriniumgroup.eriperf.opts.scheduling.ChunkThread;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

/**
 * Entities read from disk are built among the chunk tasks, not at the end of the server's own queue. The game's flush
 * runs those still waiting, so that a save that waits for them ends: C2ME runs chunk tasks in a loop of its own instead.
 */
@Mixin(EntityStorage.class)
public abstract class MixinEntityStorage {
    @Shadow
    @Final
    private ServerLevel level;

    @ModifyArg(method = "loadEntities", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenApplyAsync(Ljava/util/function/Function;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private Executor eriperf$amongChunkTasks(Executor queued) {
        Executor chunkThread = ((ChunkThread) this.level.getChunkSource().chunkMap).eriperf$chunkThread();
        return task -> {
            this.eriperf$toBuild.add(task);
            chunkThread.execute(this::eriperf$buildOne);
        };
    }

    @Unique
    private final Queue<Runnable> eriperf$toBuild = new ConcurrentLinkedQueue<>();

    @Inject(method = "flush", at = @At("TAIL"))
    private void eriperf$buildWhatWaits(boolean sync, CallbackInfo ci) {
        while (!this.eriperf$toBuild.isEmpty()) {
            eriperf$buildOne();
        }
    }

    @Unique
    private void eriperf$buildOne() {
        Runnable task = this.eriperf$toBuild.poll();
        if (task != null) {
            task.run();
        }
    }
}
