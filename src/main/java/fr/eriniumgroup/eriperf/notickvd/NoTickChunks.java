package fr.eriniumgroup.eriperf.notickvd;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;

public final class NoTickChunks {
    private NoTickChunks() {
    }

    /** The complete chunk of a holder, ticking or not; null if there is none yet. */
    public static LevelChunk accessible(ChunkHolder holder) {
        LevelChunk chunk = holder.getFullChunk();
        return chunk != null ? chunk : holder.getTickingChunk();
    }
}
