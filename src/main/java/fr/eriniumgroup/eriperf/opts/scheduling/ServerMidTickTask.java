/*
 * Ported from C2ME (c2me-opts-scheduling, ServerMidTickTask),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.scheduling;

import net.minecraft.server.level.ServerLevel;

/** Implemented on the server: a waiting chunk task of the level, run in the middle of a tick. */
public interface ServerMidTickTask {
    void eriperf$runChunkTaskMidTick(ServerLevel level);
}
