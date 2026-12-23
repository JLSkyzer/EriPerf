/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.rewrites.chunkio.StorageIOWorker;
import fr.eriniumgroup.eriperf.threading.chunkio.ChunkIoThreads;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.BitSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** The game's writer gets a thread of its own, and looks for old chunks without blocking a thread on each one. */
@Mixin(IOWorker.class)
public abstract class MixinIOWorker {
    @Shadow
    @Final
    private static Logger LOGGER;

    @Unique
    private ExecutorService eriperf$thread;

    @Shadow
    public abstract CompletableFuture<Void> scanChunk(ChunkPos pos, StreamTagVisitor visitor);

    @Shadow
    private boolean isOldChunk(CompoundTag tag) {
        throw new AssertionError();
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;ioPool()Ljava/util/concurrent/ExecutorService;"))
    private ExecutorService eriperf$ownThread(Operation<ExecutorService> original) {
        // The replacement of rewrites-chunkio never uses the game's mailbox.
        if ((Object) this instanceof StorageIOWorker) {
            return original.call();
        }
        this.eriperf$thread = ChunkIoThreads.create();
        return this.eriperf$thread;
    }

    @Inject(method = "close", at = @At("RETURN"))
    private void eriperf$stopOwnThread(CallbackInfo ci) {
        if (this.eriperf$thread == null) {
            return;
        }
        this.eriperf$thread.shutdown();
        try {
            if (!this.eriperf$thread.awaitTermination(10, TimeUnit.SECONDS)) {
                LOGGER.warn("The chunk writer's thread did not stop");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Inject(method = "createOldDataForRegion", at = @At("HEAD"), cancellable = true)
    private void eriperf$scanWithoutBlocking(int regionX, int regionZ, CallbackInfoReturnable<CompletableFuture<BitSet>> cir) {
        BitSet old = new BitSet();
        CompletableFuture<?>[] scans = ChunkPos.rangeClosed(ChunkPos.minFromRegion(regionX, regionZ),
                ChunkPos.maxFromRegion(regionX, regionZ)).map(pos -> {
            CollectFields fields = new CollectFields(new FieldSelector(IntTag.TYPE, "DataVersion"),
                    new FieldSelector(CompoundTag.TYPE, "blending_data"));
            return scanChunk(pos, fields).thenRun(() -> {
                Tag result = fields.getResult();
                if (result instanceof CompoundTag tag && isOldChunk(tag)) {
                    synchronized (old) {
                        old.set(pos.getRegionLocalZ() * 32 + pos.getRegionLocalX());
                    }
                }
            }).exceptionally(error -> {
                LOGGER.warn("Failed to scan chunk {}", pos, error);
                return null;
            });
        }).toArray(CompletableFuture[]::new);
        cir.setReturnValue(CompletableFuture.allOf(scans).thenApply(unused -> old));
    }
}
