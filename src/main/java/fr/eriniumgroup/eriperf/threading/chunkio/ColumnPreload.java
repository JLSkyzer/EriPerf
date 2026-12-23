package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** A section storage whose column can be read ahead, off the server thread, and filled in on it. */
public interface ColumnPreload {
    /** Server thread only. Completes with null when the column is already in memory or could not be read. */
    CompletableFuture<Optional<CompoundTag>> eriperf$readColumn(ChunkPos pos);

    /** Server thread only. Does nothing when there is nothing to apply or the column is in memory by now. */
    void eriperf$applyColumn(ChunkPos pos, @Nullable Optional<CompoundTag> data);
}
