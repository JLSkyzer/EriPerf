/*
 * Ported from C2ME (c2me-opts-chunk-access, common.CurrentWorldGenState),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.chunkaccess;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The chunks around the generation step a thread is running: code that asks the level for one of them during the step
 * gets it at once, without going through the server thread, which may be waiting for that very step.
 */
public final class WorldgenNeighbours {
    private static final ThreadLocal<WorldgenNeighbours> CURRENT = new ThreadLocal<>();

    private final ServerLevel level;
    private final List<ChunkAccess> chunks;

    private WorldgenNeighbours(ServerLevel level, List<ChunkAccess> chunks) {
        this.level = level;
        this.chunks = chunks;
    }

    /** Returns what was there before, to give back to {@link #leave}. */
    @Nullable
    public static WorldgenNeighbours enter(ServerLevel level, List<ChunkAccess> chunks) {
        WorldgenNeighbours before = CURRENT.get();
        CURRENT.set(new WorldgenNeighbours(level, chunks));
        return before;
    }

    public static void leave(@Nullable WorldgenNeighbours before) {
        if (before == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(before);
        }
    }

    /** Null if this thread runs no step of this level, or the step does not have that chunk at all. */
    @Nullable
    public static ChunkAccess find(ServerLevel level, int x, int z) {
        WorldgenNeighbours current = CURRENT.get();
        // C2ME does not compare the levels, and would hand a chunk of the wrong dimension.
        if (current == null || current.level != level) {
            return null;
        }
        ChunkPos first = current.chunks.get(0).getPos();
        int index = indexOf(x - first.x, z - first.z, current.chunks.size());
        if (index < 0) {
            return null;
        }
        ChunkAccess chunk = current.chunks.get(index);
        return chunk instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : chunk;
    }

    /** Place of the chunk at that offset from the first one in a square list, or -1 outside it. */
    static int indexOf(int dx, int dz, int size) {
        int side = (int) Math.sqrt(size);
        return dx < 0 || dz < 0 || dx >= side || dz >= side ? -1 : dx + dz * side;
    }
}
