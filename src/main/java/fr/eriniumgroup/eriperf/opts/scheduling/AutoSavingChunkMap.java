/*
 * Ported from C2ME (c2me-opts-scheduling, idle_tasks.IThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.scheduling;

import net.minecraft.world.level.ChunkPos;

/** Implemented on the chunk map: the changed chunks waiting to be saved. */
public interface AutoSavingChunkMap {
    void eriperf$chunkChanged(ChunkPos pos);

    /** Saves one chunk left alone long enough; false if there is none. Server thread only. */
    boolean eriperf$saveOneChangedChunk();
}
