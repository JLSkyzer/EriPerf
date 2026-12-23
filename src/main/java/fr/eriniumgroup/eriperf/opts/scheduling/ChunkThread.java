/*
 * Ported from C2ME (c2me-opts-scheduling, IThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.scheduling;

import java.util.concurrent.Executor;

/** Implemented on the chunk map: the executor of the thread that owns the chunks. */
public interface ChunkThread {
    Executor eriperf$chunkThread();
}
