/*
 * Ported from C2ME (c2me-opts-chunk-access, async_chunk_request.MixinServerChunkManager),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkaccess.asyncrequest;

import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.opts.chunkaccess.RequestedChunks;
import fr.eriniumgroup.eriperf.opts.chunkaccess.WorldgenNeighbours;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.concurrent.CompletableFuture;

/**
 * A chunk asked from another thread. The game makes the server thread itself wait for it; here the server thread only
 * files the request and goes on, the asking thread waits, and a ticket keeps the chunk wanted until it is there.
 */
// Above the default priority: Canary and Radium rewrite getChunk, and nothing of the same priority may inject into it.
@Mixin(value = ServerChunkCache.class, priority = 1100)
public abstract class MixinServerChunkCache {
    @Unique
    private static final Logger eriperf$LOGGER = LoggerFactory.getLogger("EriPerf");

    @Shadow
    @Final
    Thread mainThread;

    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    @Final
    public ChunkMap chunkMap;

    @Shadow
    @Final
    private DistanceManager distanceManager;

    @Shadow
    abstract boolean runDistanceManagerUpdates();

    @Shadow
    @Nullable
    private ChunkHolder getVisibleChunkIfPresent(long pos) {
        throw new AssertionError();
    }

    @Shadow
    private boolean chunkAbsent(@Nullable ChunkHolder holder, int ticketLevel) {
        throw new AssertionError();
    }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("HEAD"), cancellable = true)
    private void eriperf$getOffThread(int x, int z, ChunkStatus status, boolean create,
                                      CallbackInfoReturnable<ChunkAccess> cir) {
        if (Thread.currentThread() == this.mainThread) {
            return;
        }
        ChunkAccess near = WorldgenNeighbours.find(this.level, x, z);
        if (near != null) {
            if (near.getStatus().isOrAfter(status)) {
                cir.setReturnValue(near);
                return;
            }
            // A neighbour of the step that runs here, not far enough yet: waiting for it would likely wait for this
            // very step.
            if (!create) {
                cir.setReturnValue(null);
                return;
            }
            eriperf$LOGGER.warn("A generation step asks for chunk {} {} at {} while it is only at {}: the step may never end",
                    x, z, status, near.getStatus());
        }
        cir.setReturnValue(eriperf$request(x, z, status, create).join());
    }

    @Unique
    private CompletableFuture<ChunkAccess> eriperf$request(int x, int z, ChunkStatus status, boolean create) {
        BlockableEventLoop<Runnable> chunkThread = ((ChunkMapAccessor) this.chunkMap).eriperf$mainThreadExecutor();
        return CompletableFuture.supplyAsync(() -> {
            ChunkPos pos = new ChunkPos(x, z);
            int ticketLevel = ChunkLevel.byStatus(status);
            ChunkHolder holder = getVisibleChunkIfPresent(pos.toLong());
            if (create) {
                // Also when the chunk is already wanted, unlike C2ME: what wants it may give up before it is ready.
                this.distanceManager.addTicket(RequestedChunks.TICKET, pos, ticketLevel, pos);
                if (chunkAbsent(holder, ticketLevel)) {
                    runDistanceManagerUpdates();
                    holder = getVisibleChunkIfPresent(pos.toLong());
                    if (chunkAbsent(holder, ticketLevel)) {
                        throw Util.pauseInIde(new IllegalStateException("No chunk holder after ticket has been added"));
                    }
                }
            }
            CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> chunk =
                    chunkAbsent(holder, ticketLevel) ? ChunkHolder.UNLOADED_CHUNK_FUTURE
                            : holder.getOrScheduleFuture(status, this.chunkMap);
            if (create) {
                chunk.whenCompleteAsync((result, error) ->
                        this.distanceManager.removeTicket(RequestedChunks.TICKET, pos, ticketLevel, pos), chunkThread);
            }
            return chunk;
        }, chunkThread).thenCompose(chunk -> chunk).thenApply(result -> result.map(chunk -> chunk, failure -> {
            if (create) {
                throw Util.pauseInIde(new IllegalStateException("Chunk not there when requested: " + failure));
            }
            return null;
        }));
    }
}
