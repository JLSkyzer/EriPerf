/*
 * Ported from C2ME (c2me-threading-chunkio, AsyncSerializationManager), Copyright (c) 2021-2024 ishland and
 * contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Everything the serialization of a chunk must not read off the server thread, copied on it when the chunk unloads:
 * what runs mod code (block entities, capabilities, structure pieces) and what the unload then drops (block entities,
 * light). The game's own serializer runs afterwards on a worker and is given these copies, so other mods' changes to it
 * still apply.
 */
public final class SaveSnapshot {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf chunk save");
    private static final ThreadLocal<SaveSnapshot> CURRENT = new ThreadLocal<>();

    public final ChunkAccess chunk;
    public final long gameTime;
    public final Set<BlockPos> blockEntityPositions;
    private final Map<BlockPos, CompoundTag> blockEntities;
    @Nullable
    public final CompoundTag capabilities;
    public final CompoundTag structures;
    /** {@code block_ticks} and {@code fluid_ticks}, as the game writes them. */
    public final CompoundTag ticks;
    private final Map<LightLayer, LayerLightEventListener> light;

    private SaveSnapshot(ChunkAccess chunk, long gameTime, Set<BlockPos> blockEntityPositions,
                         Map<BlockPos, CompoundTag> blockEntities, @Nullable CompoundTag capabilities,
                         CompoundTag structures, CompoundTag ticks, Map<LightLayer, LayerLightEventListener> light) {
        this.chunk = chunk;
        this.gameTime = gameTime;
        this.blockEntityPositions = blockEntityPositions;
        this.blockEntities = blockEntities;
        this.capabilities = capabilities;
        this.structures = structures;
        this.ticks = ticks;
        this.light = light;
    }

    /** Server thread only. {@code structures} and {@code ticks} are what the game's own methods write for this chunk. */
    public static SaveSnapshot capture(ServerLevel level, ChunkAccess chunk, CompoundTag structures, CompoundTag ticks) {
        Set<BlockPos> positions = chunk.getBlockEntitiesPos();
        Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
        for (BlockPos pos : positions) {
            CompoundTag tag = chunk.getBlockEntityNbtForSaving(pos);
            if (tag != null) {
                // A mod may hand out a tag it keeps changing.
                blockEntities.put(pos, tag.copy());
            }
        }

        CompoundTag capabilities = null;
        if (chunk instanceof LevelChunk levelChunk) {
            try {
                CompoundTag tag = levelChunk.writeCapsToNBT();
                // The provider may hand out a tag it keeps changing.
                capabilities = tag == null ? null : tag.copy();
            } catch (Exception e) {
                LOGGER.error("A capability provider has thrown an exception trying to write state. It will not persist. "
                        + "Report this to the mod author", e);
            }
        }

        LevelLightEngine engine = level.getChunkSource().getLightEngine();
        Map<LightLayer, LayerLightEventListener> light = new LinkedHashMap<>();
        for (LightLayer layer : LightLayer.values()) {
            LayerLightEventListener listener = engine.getLayerListener(layer);
            Map<SectionPos, DataLayer> data = new HashMap<>();
            for (int y = engine.getMinLightSection(); y < engine.getMaxLightSection(); y++) {
                SectionPos section = SectionPos.of(chunk.getPos(), y);
                DataLayer layerData = listener.getDataLayerData(section);
                if (layerData != null) {
                    data.put(section, layerData.copy());
                }
            }
            light.put(layer, new LightCopy(data));
        }
        return new SaveSnapshot(chunk, level.getGameTime(), positions, blockEntities, capabilities, structures, ticks,
                light);
    }

    /** What was captured for this position, or null as the game answers for a missing block entity. */
    @Nullable
    public CompoundTag blockEntity(BlockPos pos) {
        return blockEntities.get(pos);
    }

    public LayerLightEventListener light(LightLayer layer) {
        return light.get(layer);
    }

    /** Runs the serialization with this snapshot in place of the live data, on this thread. */
    public <T> T apply(Supplier<T> serialization) {
        SaveSnapshot previous = CURRENT.get();
        CURRENT.set(this);
        try {
            return serialization.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** The snapshot of the chunk being serialized on this thread, if any. */
    @Nullable
    public static SaveSnapshot current() {
        return CURRENT.get();
    }
}
