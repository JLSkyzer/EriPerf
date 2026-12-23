/*
 * Ported from C2ME (c2me-opts-scheduling, enhanced_autosave.MixinChunk),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.scheduling;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/** Where every write of a chunk's "unsaved" flag ends up. Called from any thread. */
public final class ChangedChunks {
    private ChangedChunks() {
    }

    public static void mark(ChunkAccess chunk) {
        if (chunk instanceof LevelChunk loaded && loaded.isUnsaved() && loaded.getLevel() instanceof ServerLevel level) {
            ((AutoSavingChunkMap) level.getChunkSource().chunkMap).eriperf$chunkChanged(loaded.getPos());
        }
    }
}
