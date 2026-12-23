package fr.eriniumgroup.eriperf.notickvd;

import net.minecraft.server.level.ChunkHolder;

public interface NoTickChunkMap {
    ChunkHolder eriperf$updatingHolder(long pos);
}
