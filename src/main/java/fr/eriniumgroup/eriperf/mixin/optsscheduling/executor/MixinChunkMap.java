/*
 * Ported from C2ME (c2me-opts-scheduling, task_scheduling.MixinThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.executor;

import fr.eriniumgroup.eriperf.opts.scheduling.ChunkThread;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.Executor;

/**
 * Small steps that follow one another run at once when already on the thread of the chunks, instead of waiting in the
 * priority queue. The step to a full chunk stays there, unlike in C2ME: it fires Forge's {@code ChunkEvent.Load}, and a
 * mod that asks for a chunk then would enter the ticket updates that are running.
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements ChunkThread {
    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    @Unique
    private final Executor eriperf$atOnceIfThere = task -> {
        if (this.mainThreadExecutor.isSameThread()) {
            task.run();
        } else {
            this.mainThreadExecutor.execute(task);
        }
    };

    @Override
    public Executor eriperf$chunkThread() {
        return this.mainThreadExecutor;
    }

    @ModifyArg(method = "prepareEntityTickingChunk", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenApplyAsync(Ljava/util/function/Function;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private Executor eriperf$entityTickingAtOnce(Executor queued) {
        return this.eriperf$atOnceIfThere;
    }

    /** The executors of prepareAccessibleChunk and of the two steps of prepareTickingChunk. */
    @SuppressWarnings("UnresolvedMixinReference")
    @Inject(method = {"lambda$prepareAccessibleChunk$50", "lambda$prepareTickingChunk$47",
            "lambda$prepareTickingChunk$40", "m_214857_", "m_214920_", "m_214942_"},
            at = @At("HEAD"), cancellable = true, require = 3)
    private void eriperf$atOnce(ChunkHolder holder, Runnable task, CallbackInfo ci) {
        this.eriperf$atOnceIfThere.execute(task);
        ci.cancel();
    }
}
