/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.rewrites.chunkio;

import com.google.common.base.Preconditions;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.base.WorkerPool;
import fr.eriniumgroup.eriperf.opts.chunkio.ChunkCompression;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

/**
 * Stands where the game puts its {@link IOWorker}: same type, same calls, but everything goes to a {@link StorageThread}.
 * The game's own state is built by the superclass constructor with no folder and is emptied right after by
 * {@code MixinIOWorker}, so a call that was not replaced here fails at once instead of silently using it.
 */
public final class StorageIOWorker extends IOWorker {
    private final StorageThread backend;

    public StorageIOWorker(Path directory, boolean sync, String name) {
        super(null, sync, name);
        this.backend = new StorageThread(new GameRegions(directory, sync), name, Readers.POOL, WorkerPool.get(),
                ChunkCompression.current());
    }

    /**
     * Chunk data is read on threads of its own, shared by every level: generation steps on the worker threads wait for
     * these reads (old chunks to blend with, structures), and could otherwise hold every thread the reads need.
     */
    private static final class Readers {
        static final ExecutorService POOL = WorkerPool.create(Settings.get().threads().threads(), "reader");
    }

    @Override
    public CompletableFuture<Void> store(ChunkPos pos, @Nullable CompoundTag nbt) {
        this.backend.setChunkData(pos.toLong(), nbt);
        return CompletableFuture.completedFuture(null);
    }

    /** A chunk already serialized, as {@code NbtIo} writes it. */
    public void storeRaw(ChunkPos pos, byte[] data) {
        this.backend.setChunkData(pos.toLong(), data);
    }

    @Override
    public CompletableFuture<Optional<CompoundTag>> loadAsync(ChunkPos pos) {
        return this.backend.getChunkData(pos.toLong(), null).thenApply(Optional::ofNullable);
    }

    @Override
    public CompletableFuture<Void> synchronize(boolean flush) {
        return this.backend.flush(flush);
    }

    @Override
    public CompletableFuture<Void> scanChunk(ChunkPos pos, StreamTagVisitor visitor) {
        Preconditions.checkNotNull(visitor, "visitor");
        return this.backend.getChunkData(pos.toLong(), visitor).thenApply(unused -> null);
    }

    /** Unlike C2ME's, this waits until everything pending is on disk and the files are closed, as the game's does. */
    @Override
    public void close() {
        this.backend.close().join();
    }
}
