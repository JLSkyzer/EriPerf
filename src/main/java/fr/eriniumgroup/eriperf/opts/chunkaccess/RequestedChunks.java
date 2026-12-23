/*
 * Ported from C2ME (c2me-opts-chunk-access, async_chunk_request),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.chunkaccess;

import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;

/** The ticket that keeps a chunk asked from another thread wanted until it is there. */
public final class RequestedChunks {
    public static final TicketType<ChunkPos> TICKET =
            TicketType.create("eriperf_async_load", Comparator.comparingLong(ChunkPos::toLong));

    private RequestedChunks() {
    }
}
