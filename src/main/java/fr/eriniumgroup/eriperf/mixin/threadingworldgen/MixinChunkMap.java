/*
 * Ported from C2ME (c2me-threading-worldgen, MixinThreadedAnvilChunkStorage, MixinChunkHolder, cancellation; c2me-base, scheduler), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.base.WorkerPool;
import fr.eriniumgroup.eriperf.threading.worldgen.AskedChunk;
import fr.eriniumgroup.eriperf.threading.worldgen.ParallelGeneration;
import fr.eriniumgroup.eriperf.threading.worldgen.SchedulingManager;
import fr.eriniumgroup.eriperf.threading.worldgen.SerialQueue;
import fr.eriniumgroup.eriperf.threading.worldgen.WorldgenLevel;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.IntFunction;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements WorldgenLevel {
    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    @Shadow
    protected abstract void releaseLightTicket(ChunkPos pos);

    @Shadow
    @javax.annotation.Nullable
    protected abstract ChunkHolder getVisibleChunkIfPresent(long pos);

    @Unique
    private final SchedulingManager eriperf$scheduling = ParallelGeneration.newScheduler();

    @Unique
    private final SerialQueue eriperf$serial = new SerialQueue();

    @Override
    public SchedulingManager eriperf$scheduling() {
        return this.eriperf$scheduling;
    }

    @Override
    public SerialQueue eriperf$serial() {
        return this.eriperf$serial;
    }

    @Override
    public void eriperf$dropLightTicket(ChunkPos pos) {
        releaseLightTicket(pos);
    }

    /**
     * Each step asks for the one before it first, so that steps are prepared from several threads; and a step given up
     * because the chunk was no longer wanted is asked again if it is wanted after all.
     */
    @WrapMethod(method = "schedule")
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> eriperf$prepare(
            ChunkHolder holder, ChunkStatus status,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        ChunkMap map = (ChunkMap) (Object) this;
        CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> result;
        if (status == ChunkStatus.EMPTY) {
            // Loading keeps its books on the server thread.
            result = this.mainThreadExecutor.isSameThread() ? original.call(holder, status)
                    : CompletableFuture.supplyAsync(() -> original.call(holder, status), this.mainThreadExecutor)
                    .thenCompose(Function.identity());
        } else {
            Executor executor = Settings.get().asyncScheduling() ? Runnable::run : task -> {
                if (this.mainThreadExecutor.isSameThread()) {
                    task.run();
                } else {
                    this.mainThreadExecutor.execute(task);
                }
            };
            result = holder.getOrScheduleFuture(status.getParent(), map)
                    .thenComposeAsync(parent -> {
                        parent.left().ifPresent(chunk -> ((AskedChunk) chunk).eriperf$askedBy(holder));
                        return original.call(holder, status);
                    }, executor);
        }
        return result.thenCompose(either -> {
            if (either.right().isEmpty()) {
                return CompletableFuture.completedFuture(either);
            }
            return CompletableFuture.supplyAsync(() -> ChunkLevel.generationStatus(holder.getTicketLevel()).isOrAfter(status)
                    ? map.schedule(holder, status)
                    : CompletableFuture.completedFuture(either), this.mainThreadExecutor)
                    .thenCompose(Function.identity());
        });
    }

    /** Gathers the neighbours of a step off the server thread. */
    @WrapOperation(method = "scheduleChunkGeneration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;getChunkRangeFuture(Lnet/minecraft/server/level/ChunkHolder;ILjava/util/function/IntFunction;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Either<List<ChunkAccess>, ChunkHolder.ChunkLoadingFailure>> eriperf$gatherAside(
            ChunkMap map, ChunkHolder holder, int range, IntFunction<ChunkStatus> statuses,
            Operation<CompletableFuture<Either<List<ChunkAccess>, ChunkHolder.ChunkLoadingFailure>>> original) {
        return holder.getOrScheduleFuture(statuses.apply(0), map)
                .thenComposeAsync(unused -> original.call(map, holder, range, statuses), task -> {
                    if (!Settings.get().asyncScheduling()) {
                        this.mainThreadExecutor.execute(task);
                    } else if (this.mainThreadExecutor.isSameThread()) {
                        WorkerPool.get().execute(task);
                    } else {
                        task.run();
                    }
                });
    }

    /** Off the server thread, only the copy of the chunk map made for readers can be read. */
    @WrapOperation(method = "getChunkRangeFuture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;getUpdatingChunkIfPresent(J)Lnet/minecraft/server/level/ChunkHolder;"))
    private ChunkHolder eriperf$readTheReadersMap(ChunkMap map, long pos, Operation<ChunkHolder> original) {
        return this.mainThreadExecutor.isSameThread() ? original.call(map, pos) : getVisibleChunkIfPresent(pos);
    }

    /** The game's single generation queue is not used: the step takes its turn in the scheduler. */
    @WrapMethod(method = {"lambda$scheduleChunkGeneration$23", "m_214956_"})
    private void eriperf$startAtOnce(ChunkHolder holder, Runnable task, Operation<Void> original) {
        task.run();
    }

    /** The ticket kept while a chunk is being lit reaches further: neighbours are no longer generated one by one. */
    @WrapOperation(method = {"schedule", "lambda$releaseLightTicket$30", "m_287046_"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkLevel;byStatus(Lnet/minecraft/world/level/chunk/ChunkStatus;)I"),
            require = 2)
    private int eriperf$lightTicketLevel(ChunkStatus status, Operation<Integer> original) {
        return status == ChunkStatus.LIGHT ? original.call(ChunkStatus.STRUCTURE_STARTS) - 2 : original.call(status);
    }

    @Inject(method = "updateChunkScheduling", at = @At("RETURN"))
    private void eriperf$followTicketLevels(long pos, int level, ChunkHolder holder, int oldLevel,
                                            CallbackInfoReturnable<ChunkHolder> cir) {
        this.eriperf$scheduling.updatePriorityFromLevel(pos, level);
    }
}
