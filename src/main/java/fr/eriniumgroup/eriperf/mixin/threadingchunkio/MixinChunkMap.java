/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.ByteSaves;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.ChunkDataSerializer;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.PreparedSaves;
import fr.eriniumgroup.eriperf.base.WorkerPool;
import fr.eriniumgroup.eriperf.threading.chunkio.BlendingAware;
import fr.eriniumgroup.eriperf.threading.chunkio.BlendingInfo;
import fr.eriniumgroup.eriperf.threading.chunkio.ChunkRead;
import fr.eriniumgroup.eriperf.threading.chunkio.ChunkReadFailure;
import fr.eriniumgroup.eriperf.threading.chunkio.ColumnPreload;
import fr.eriniumgroup.eriperf.threading.chunkio.PendingSaves;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveInFlight;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveSnapshot;
import fr.eriniumgroup.eriperf.threading.chunkio.UnreadableChunks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Chunks are read into game objects and turned back into data on the mod's workers. The game's own steps still run on
 * the server thread, in their order: they are handed what was prepared for them.
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements PreparedSaves {
    @Unique
    private static final Logger eriperf$LOGGER = LoggerFactory.getLogger("EriPerf chunk io");

    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    @Final
    private PoiManager poiManager;

    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    @Unique
    private final PendingSaves eriperf$pending = new PendingSaves();

    @Unique
    private final Map<ChunkAccess, SaveInFlight> eriperf$saving = new IdentityHashMap<>();

    /** The delayed save being finished right now, if any. */
    @Unique
    private SaveInFlight eriperf$finishing;

    // Loading

    @WrapOperation(method = "scheduleChunkLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;readChunk(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> eriperf$readAfterSave(ChunkMap map, ChunkPos pos,
                                                                          Operation<CompletableFuture<Optional<CompoundTag>>> original) {
        CompletableFuture<Void> save = this.eriperf$pending.after(pos.toLong());
        return save.isDone() ? original.call(map, pos) : save.thenCompose(unused -> original.call(map, pos));
    }

    @WrapOperation(method = "scheduleChunkLoad", at = @At(value = "INVOKE", remap = false, target = "Ljava/util/concurrent/CompletableFuture;thenApplyAsync(Ljava/util/function/Function;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Object> eriperf$readOffThread(CompletableFuture<Optional<CompoundTag>> data,
                                                           Function<Optional<CompoundTag>, Object> gameStep,
                                                           Executor serverThread,
                                                           Operation<CompletableFuture<Object>> original,
                                                           @Local(argsOnly = true) ChunkPos pos) {
        ServerLevel level = this.level;
        PoiManager poiManager = this.poiManager;
        ColumnPreload preload = (ColumnPreload) poiManager;
        CompletableFuture<ChunkRead> read = data.handleAsync(
                (tag, error) -> ChunkRead.of(level, poiManager, pos, tag, error), WorkerPool.get());
        Function<ChunkRead, Object> finish = result -> {
            if (result.tag != null && result.tag.isPresent()) {
                preload.eriperf$applyColumn(pos, result.poi);
            }
            Object loaded = result.finish(gameStep);
            if (loaded instanceof Either<?, ?> either) {
                either.left().ifPresent(chunk -> eriperf$lookForOldChunks((ChunkAccess) chunk));
            }
            return loaded;
        };
        return original.call(read.thenCombine(preload.eriperf$readColumn(pos), ChunkRead::withPoi), finish, serverThread);
    }

    @WrapOperation(method = {"lambda$scheduleChunkLoad$19", "m_288112_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;read(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/ai/village/poi/PoiManager;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/chunk/ProtoChunk;"))
    private ProtoChunk eriperf$useReadChunk(ServerLevel level, PoiManager poiManager, ChunkPos pos, CompoundTag tag,
                                            Operation<ProtoChunk> original) {
        ChunkRead read = ChunkRead.current();
        if (read != null && read.tag != null && read.tag.orElse(null) == tag) {
            return read.take();
        }
        return original.call(level, poiManager, pos, tag);
    }

    /**
     * The game then does what it always does with an exception here: it regenerates the chunk. Unlike the unmodded
     * game, this says so and keeps what was stored. C2ME instead fails the chunk's future by default, which on Forge
     * can stop the server's shutdown and lose the other chunks.
     */
    @Inject(method = "handleChunkLoadFailure", at = @At("HEAD"))
    private void eriperf$keepWhatCannotBeRead(Throwable error, ChunkPos pos,
                                             CallbackInfoReturnable<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> cir) {
        ChunkReadFailure failure = ChunkReadFailure.find(error);
        if (failure == null) {
            return;
        }
        eriperf$LOGGER.error("{}: the game will regenerate it", failure.getMessage(), failure.getCause());
        if (failure.data == null) {
            return;
        }
        ResourceLocation dimension = this.level.dimension().location();
        try {
            Path kept = UnreadableChunks.keep(this.level.getServer().getWorldPath(LevelResource.ROOT)
                    .resolve("eriperf-unreadable-chunks").resolve(dimension.getNamespace() + "_" + dimension.getPath()),
                    pos, failure.data);
            eriperf$LOGGER.error("What was stored for chunk {} is kept in {}", pos, kept.normalize());
        } catch (Exception e) {
            eriperf$LOGGER.error("Couldn't keep what was stored for chunk {}", pos, e);
        }
    }

    @Unique
    private void eriperf$lookForOldChunks(ChunkAccess chunk) {
        if (!(chunk instanceof ProtoChunk proto) || (proto.getBelowZeroRetrogen() == null
                && proto.getStatus().getChunkType() != ChunkStatus.ChunkType.PROTOCHUNK)) {
            return;
        }
        IOWorker worker = ((ChunkStorageAccessor) this).eriperf$worker();
        ChunkPos pos = chunk.getPos();
        int range = BlenderAccessor.eriperf$blendingRange();
        List<CompletableFuture<BitSet>> regions = new ArrayList<>(4);
        BlendingInfo.forEachRegion(pos, range,
                (x, z) -> regions.add(((IOWorkerInvoker) worker).eriperf$oldChunksOfRegion(x, z)));
        ((BlendingAware) proto).eriperf$setNeedBlending(CompletableFuture
                .allOf(regions.toArray(CompletableFuture[]::new))
                .thenApply(unused -> BlendingInfo.needsBlending(pos, range,
                        regions.stream().map(CompletableFuture::join).toList())));
    }

    @Override
    public SaveInFlight eriperf$prepared(ChunkAccess chunk) {
        SaveInFlight save = this.eriperf$finishing;
        return save != null && save.chunk == chunk ? save : null;
    }

    // Saving a chunk that unloads

    @WrapOperation(method = {"lambda$scheduleUnload$14", "m_202998_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z"))
    private boolean eriperf$saveOffThread(ChunkMap map, ChunkAccess chunk, Operation<Boolean> original) {
        if (!chunk.isUnsaved()) {
            return original.call(map, chunk);
        }
        ServerLevel level = this.level;
        SaveSnapshot snapshot;
        try {
            CompoundTag ticks = new CompoundTag();
            ChunkSerializerInvoker.eriperf$saveTicks(level, ticks, chunk.getTicksForSerialization());
            CompoundTag structures = ChunkSerializerInvoker.eriperf$packStructureData(
                    StructurePieceSerializationContext.fromLevel(level), chunk.getPos(), chunk.getAllStarts(),
                    chunk.getAllReferences());
            snapshot = SaveSnapshot.capture(level, chunk, structures, ticks);
        } catch (Exception e) {
            eriperf$LOGGER.warn("Couldn't copy chunk {} to save it off the server thread, saving it now", chunk.getPos(), e);
            return original.call(map, chunk);
        }
        SaveInFlight save = new SaveInFlight(chunk, snapshot);
        save.onFailure(t -> eriperf$LOGGER.error("Failed to unload chunk {}", chunk.getPos(), t));
        this.eriperf$saving.put(chunk, save);
        this.eriperf$pending.add(chunk.getPos().toLong(), save.done);
        // With rewrites-chunk-serializer, the worker writes the bytes itself from the same copy.
        CompletableFuture<Void> serialized = ((Object) this) instanceof ByteSaves bytes && bytes.eriperf$savesAsBytes()
                ? CompletableFuture.supplyAsync(() -> ChunkDataSerializer.write(level, chunk, snapshot), WorkerPool.get())
                        .thenAccept(data -> save.bytes = data)
                : CompletableFuture.supplyAsync(() -> snapshot.apply(() -> ChunkSerializer.write(level, chunk)), WorkerPool.get())
                        .thenAccept(data -> save.data = data);
        serialized.whenCompleteAsync((unused, error) -> {
            if (error != null) {
                eriperf$LOGGER.warn("Couldn't serialize chunk {} off the server thread, doing it now", chunk.getPos(), error);
            }
            eriperf$finishSave(map, save, original);
        }, this.mainThreadExecutor);
        return true;
    }

    /** Server thread: the game's own save (its checks, the save event, the write), then what waited for it. */
    @Unique
    private void eriperf$finishSave(ChunkMap map, SaveInFlight save, Operation<Boolean> original) {
        ChunkAccess chunk = save.chunk;
        SaveInFlight outer = this.eriperf$finishing;
        this.eriperf$finishing = save;
        // A save listener asking for this chunk reads it as the unmodded game would, without waiting for this write.
        this.eriperf$pending.forget(chunk.getPos().toLong());
        try {
            original.call(map, chunk);
        } catch (Throwable t) {
            eriperf$LOGGER.error("Failed to save chunk {}", chunk.getPos(), t);
        } finally {
            this.eriperf$finishing = outer;
            this.eriperf$saving.remove(chunk, save);
            save.finish();
        }
    }

    /**
     * Until the delayed save runs the chunk still says it is unsaved, and the game, which still lists it for the rest
     * of the tick, would save it again from live data whose light is already gone.
     */
    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At("HEAD"), cancellable = true)
    private void eriperf$savedByTheOneInFlight(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        SaveInFlight save = this.eriperf$saving.get(chunk);
        if (save != null && save != this.eriperf$finishing) {
            cir.setReturnValue(false);
        }
    }

    @WrapOperation(method = {"lambda$scheduleUnload$14", "m_202998_"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;unload(Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
    private void eriperf$unloadAfterSave(ServerLevel level, LevelChunk chunk, Operation<Void> original) {
        SaveInFlight save = this.eriperf$saving.get(chunk);
        if (save == null) {
            original.call(level, chunk);
        } else {
            // The save event must still find the block entities in place.
            save.after(() -> original.call(level, chunk));
        }
    }

    @WrapOperation(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;"))
    private CompoundTag eriperf$usePrepared(ServerLevel level, ChunkAccess chunk, Operation<CompoundTag> original) {
        SaveInFlight save = this.eriperf$finishing;
        if (save == null || save.chunk != chunk) {
            return original.call(level, chunk);
        }
        // The worker failed: serialize here, still from the copy, the live light being released by now.
        return save.data != null ? save.data : save.snapshot.apply(() -> original.call(level, chunk));
    }

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void eriperf$finishSavesBeforeFlush(boolean flush, CallbackInfo ci) {
        if (flush) {
            this.mainThreadExecutor.managedBlock(this.eriperf$pending::isEmpty);
        }
    }

    /** A flush starts saves of its own while unloading: they too must be written before the writer is flushed. */
    @Inject(method = "saveAllChunks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;flushWorker()V"))
    private void eriperf$finishSavesStartedByTheFlush(boolean flush, CallbackInfo ci) {
        this.mainThreadExecutor.managedBlock(this.eriperf$pending::isEmpty);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void eriperf$finishSavesBeforeClose(CallbackInfo ci) {
        this.mainThreadExecutor.managedBlock(this.eriperf$pending::isEmpty);
    }

    @Inject(method = "hasWork", at = @At("RETURN"), cancellable = true)
    private void eriperf$savesAreWork(CallbackInfoReturnable<Boolean> cir) {
        if (!this.eriperf$pending.isEmpty()) {
            cir.setReturnValue(true);
        }
    }
}
