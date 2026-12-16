/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues;

import com.mojang.datafixers.util.Either;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReferenceArray;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Asking a holder for a status, and adding to what has to be saved, are made safe for several threads. The schedule of
 * a status is no longer done while the holder's lock is taken, so that a generation that asks for the same holder
 * again cannot wait for itself.
 */
@Mixin(ChunkHolder.class)
public abstract class MixinChunkHolder {
    @Shadow
    private int ticketLevel;
    @Shadow
    @Final
    private AtomicReferenceArray<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> futures;
    @Shadow
    private CompletableFuture<ChunkAccess> chunkToSave;

    @Shadow
    protected abstract void updateChunkToSave(
            CompletableFuture<? extends Either<? extends ChunkAccess, ChunkHolder.ChunkLoadingFailure>> future,
            String source);

    @Unique
    private final Object eriperf$schedulingMutex = new Object();

    @Unique
    private static boolean eriperf$failed(CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> future) {
        Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure> either = future.getNow(null);
        return either != null && either.right().isPresent();
    }

    /** The game's {@code getOrScheduleFuture}, rewritten: the original is not called. */
    @WrapMethod(method = "getOrScheduleFuture")
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> eriperf$getOrScheduleFuture(
            ChunkStatus status, ChunkMap map,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        int index = status.getIndex();
        CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> known = this.futures.get(index);
        if (known != null && !eriperf$failed(known)) {
            return known;
        }
        CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> placeholder;
        synchronized (this.eriperf$schedulingMutex) {
            known = this.futures.get(index);
            if (known != null && !eriperf$failed(known)) {
                return known;
            }
            if (ChunkLevel.generationStatus(this.ticketLevel).isOrAfter(status)) {
                placeholder = new CompletableFuture<>();
                this.futures.set(index, placeholder);
            } else {
                return known == null ? ChunkHolder.UNLOADED_CHUNK_FUTURE : known;
            }
        }
        CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> scheduled =
                map.schedule((ChunkHolder) (Object) this, status);
        synchronized (this) {
            this.updateChunkToSave(scheduled, "schedule " + status);
        }
        scheduled.whenComplete((either, error) -> {
            if (error != null) {
                placeholder.completeExceptionally(error);
                return;
            }
            placeholder.complete(either);
        });
        this.futures.set(index, scheduled);
        return scheduled;
    }

    @Redirect(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;updateChunkToSave(Ljava/util/concurrent/CompletableFuture;Ljava/lang/String;)V"))
    private void eriperf$synchronizedUpdateChunkToSave(ChunkHolder holder,
            CompletableFuture<? extends Either<? extends ChunkAccess, ChunkHolder.ChunkLoadingFailure>> then,
            String source) {
        synchronized (this) {
            this.updateChunkToSave(then.exceptionally(unused -> null), source);
        }
    }

    /** The game's {@code addSaveDependency}, with the lock: the original is not called. */
    @WrapMethod(method = "addSaveDependency")
    private void eriperf$addSaveDependency(String source, CompletableFuture<?> dependency, Operation<Void> original) {
        synchronized (this) {
            this.chunkToSave = this.chunkToSave.thenCombine(dependency.exceptionally(unused -> null),
                    (chunk, object) -> chunk);
        }
    }
}
