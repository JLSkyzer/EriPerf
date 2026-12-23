/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.threading.chunkio.MainThreadActions;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveSnapshot;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.Set;

/**
 * Lets the game's own reader and writer of chunks run off the server thread. Reading: points of interest,
 * capabilities and the load event are left for the server thread. Writing: what was copied on the server thread stands
 * in for the live data.
 */
@Mixin(ChunkSerializer.class)
public class MixinChunkSerializer {
    @WrapOperation(method = "read", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;checkConsistencyWithBlocks(Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/chunk/LevelChunkSection;)V"))
    private static void eriperf$checkPoiOnServerThread(PoiManager poiManager, SectionPos pos, LevelChunkSection section,
                                                       Operation<Void> original) {
        MainThreadActions.runOrDefer(() -> original.call(poiManager, pos, section));
    }

    @WrapOperation(method = "read", at = @At(value = "INVOKE", remap = false, target = "Lnet/minecraft/world/level/chunk/LevelChunk;readCapsFromNBT(Lnet/minecraft/nbt/CompoundTag;)V"))
    private static void eriperf$readCapsOnServerThread(LevelChunk chunk, CompoundTag tag, Operation<Void> original) {
        MainThreadActions.runOrDefer(() -> original.call(chunk, tag));
    }

    @WrapOperation(method = "read", at = @At(value = "INVOKE", remap = false, target = "Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z"))
    private static boolean eriperf$postOnServerThread(IEventBus bus, Event event, Operation<Boolean> original) {
        if (!MainThreadActions.collecting()) {
            return original.call(bus, event);
        }
        MainThreadActions.runOrDefer(() -> original.call(bus, event));
        return false;
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getGameTime()J"))
    private static long eriperf$gameTimeOfTheCopy(ServerLevel level, Operation<Long> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(level) : snapshot.gameTime;
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;getLayerListener(Lnet/minecraft/world/level/LightLayer;)Lnet/minecraft/world/level/lighting/LayerLightEventListener;"))
    private static LayerLightEventListener eriperf$lightOfTheCopy(LevelLightEngine engine, LightLayer layer,
                                                                  Operation<LayerLightEventListener> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(engine, layer) : snapshot.light(layer);
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getBlockEntitiesPos()Ljava/util/Set;"))
    private static Set<BlockPos> eriperf$blockEntityPositionsOfTheCopy(ChunkAccess chunk, Operation<Set<BlockPos>> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(chunk) : snapshot.blockEntityPositions;
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getBlockEntityNbtForSaving(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag eriperf$blockEntityOfTheCopy(ChunkAccess chunk, BlockPos pos, Operation<CompoundTag> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(chunk, pos) : snapshot.blockEntity(pos);
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", remap = false, target = "Lnet/minecraft/world/level/chunk/LevelChunk;writeCapsToNBT()Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag eriperf$capsOfTheCopy(LevelChunk chunk, Operation<CompoundTag> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(chunk) : snapshot.capabilities;
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;saveTicks(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;Lnet/minecraft/world/level/chunk/ChunkAccess$TicksToSave;)V"))
    private static void eriperf$ticksOfTheCopy(ServerLevel level, CompoundTag into, ChunkAccess.TicksToSave ticks,
                                                Operation<Void> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        if (snapshot == null) {
            original.call(level, into, ticks);
            return;
        }
        for (String key : snapshot.ticks.getAllKeys()) {
            into.put(key, snapshot.ticks.get(key));
        }
    }

    @WrapOperation(method = "write", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/ChunkSerializer;packStructureData(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/world/level/ChunkPos;Ljava/util/Map;Ljava/util/Map;)Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag eriperf$structuresOfTheCopy(StructurePieceSerializationContext context, ChunkPos pos,
                                                           Map<Structure, StructureStart> starts,
                                                           Map<Structure, LongSet> references,
                                                           Operation<CompoundTag> original) {
        SaveSnapshot snapshot = SaveSnapshot.current();
        return snapshot == null ? original.call(context, pos, starts, references) : snapshot.structures;
    }
}
