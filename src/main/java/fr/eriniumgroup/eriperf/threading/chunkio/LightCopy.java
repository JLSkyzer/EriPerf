/*
 * Ported from C2ME (c2me-threading-chunkio, AsyncSerializationManager.CachedLightingView), Copyright (c) 2021-2024
 * ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** One light layer of one chunk as it was when it unloaded; only its stored data can be asked. */
final class LightCopy implements LayerLightEventListener {
    private final Map<SectionPos, DataLayer> data;

    LightCopy(Map<SectionPos, DataLayer> data) {
        this.data = data;
    }

    @Override
    @Nullable
    public DataLayer getDataLayerData(SectionPos pos) {
        return data.get(pos);
    }

    @Override
    public int getLightValue(BlockPos pos) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void checkBlock(BlockPos pos) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean hasLightWork() {
        throw new UnsupportedOperationException();
    }

    @Override
    public int runLightUpdates() {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateSectionStatus(SectionPos pos, boolean empty) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setLightEnabled(ChunkPos pos, boolean enabled) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void propagateLightSources(ChunkPos pos) {
        throw new UnsupportedOperationException();
    }
}
