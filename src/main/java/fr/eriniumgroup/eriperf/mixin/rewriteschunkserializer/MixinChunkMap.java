/*
 * Ported from C2ME (c2me-rewrites-chunk-serializer), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.rewriteschunkserializer;

import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.base.CounterEvents;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.rewrites.chunkio.StorageIOWorker;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.ByteSaves;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.ChunkDataSerializer;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.ChunkSerializerCheck;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.PreparedSaves;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.SerializerGuard;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveInFlight;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.LegacyStructureDataHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements ByteSaves {
    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    private native byte markPosition(ChunkPos pos, ChunkStatus.ChunkType type);

    @Override
    public boolean eriperf$savesAsBytes() {
        return ((ChunkStorageAccessor) this).eriperf$rawWorker() instanceof StorageIOWorker
                && SerializerGuard.reason() == null;
    }

    /**
     * Where the game is about to build the chunk's tag: hand the storage thread the bytes instead. The game's own checks
     * before this stay. The save event is not posted: {@link SerializerGuard} stands aside when somebody listens to it.
     */
    @Inject(method = "save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;write(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;)Lnet/minecraft/nbt/CompoundTag;"))
    private void eriperf$saveAsBytes(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        // Set when a worker serialized this chunk as it unloaded (threading-chunkio).
        SaveInFlight save = ((Object) this) instanceof PreparedSaves saves ? saves.eriperf$prepared(chunk) : null;
        byte[] prepared = save == null ? null : save.bytes;
        if (Settings.get().verifyChunkSerializer()) {
            ChunkSerializerCheck.compare(this.level, chunk, save == null ? null : save.snapshot, prepared);
        }
        ChunkStorageAccessor storage = (ChunkStorageAccessor) this;
        if (!(storage.eriperf$rawWorker() instanceof StorageIOWorker worker) || SerializerGuard.reason() != null) {
            // Somebody listening since the worker wrote the bytes: the game's way, from the same copy.
            return;
        }
        if (save != null && prepared == null) {
            // The worker built the game's tag, or failed to: the game takes it from there.
            return;
        }
        ChunkPos pos = chunk.getPos();
        byte[] data = prepared;
        if (data == null) {
            try {
                data = ChunkDataSerializer.write(this.level, chunk, null);
            } catch (RuntimeException e) {
                LOGGER.error("EriPerf: could not write chunk {} as bytes, saving it as the game does", pos, e);
                return;
            }
        }
        worker.storeRaw(pos, data);
        if (Settings.get().counters()) {
            // The counters hear of the game's saves through the event, which this way does not post.
            CounterEvents.countSave(chunk);
        }
        if (Settings.get().verifyChunkSerializer()) {
            ChunkSerializerCheck.countSavedAsBytes(save != null);
        }
        LegacyStructureDataHandler legacy = storage.eriperf$legacyStructures();
        if (legacy != null) {
            legacy.removeIndex(pos.toLong());
        }
        this.markPosition(pos, chunk.getStatus().getChunkType());
        cir.setReturnValue(true);
    }
}
