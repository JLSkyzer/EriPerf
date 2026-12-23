package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * One chunk read off the server thread, on its way back to the game: the data the game's own step expects, the chunk
 * already built from it, what is left to do on the server thread, and the points of interest read alongside.
 */
public final class ChunkRead {
    private static ChunkRead current;

    public final ChunkPos pos;
    @Nullable
    public final Optional<CompoundTag> tag;
    @Nullable
    private final ProtoChunk chunk;
    @Nullable
    private final Throwable error;
    private final List<Runnable> deferred;
    @Nullable
    public final Optional<CompoundTag> poi;

    public ChunkRead(ChunkPos pos, @Nullable Optional<CompoundTag> tag, @Nullable ProtoChunk chunk,
                     @Nullable Throwable error, List<Runnable> deferred, @Nullable Optional<CompoundTag> poi) {
        this.pos = pos;
        this.tag = tag;
        this.chunk = chunk;
        this.error = error;
        this.deferred = deferred;
        this.poi = poi;
    }

    /** On a worker: builds the chunk from what was read, leaving out what only the server thread may do. */
    public static ChunkRead of(ServerLevel level, PoiManager poiManager, ChunkPos pos,
                               @Nullable Optional<CompoundTag> tag, @Nullable Throwable error) {
        if (error != null || tag == null || tag.isEmpty()) {
            return new ChunkRead(pos, tag, null, error, List.of(), null);
        }
        List<Runnable> deferred = new ArrayList<>();
        try {
            ProtoChunk chunk = MainThreadActions.collect(deferred,
                    () -> ChunkSerializer.read(level, poiManager, pos, tag.get()));
            return new ChunkRead(pos, tag, chunk, null, deferred, null);
        } catch (Throwable t) {
            return new ChunkRead(pos, tag, null, t, List.of(), null);
        }
    }

    @Nullable
    private CompoundTag data() {
        return tag == null ? null : tag.orElse(null);
    }

    public ChunkRead withPoi(@Nullable Optional<CompoundTag> poi) {
        return new ChunkRead(pos, tag, chunk, error, deferred, poi);
    }

    /** The read the game's step is being run for; server thread only. */
    @Nullable
    public static ChunkRead current() {
        return current;
    }

    /** Server thread only: runs the game's own step, which gets the chunk built here instead of building it. */
    public <T> T finish(Function<Optional<CompoundTag>, T> gameStep) {
        if (error != null) {
            throw new ChunkReadFailure(pos, data(), error);
        }
        ChunkRead previous = current;
        current = this;
        try {
            return gameStep.apply(tag);
        } finally {
            current = previous;
        }
    }

    /** Does what reading had to leave for the server thread, then hands the chunk over. */
    @Nullable
    public ProtoChunk take() {
        try {
            MainThreadActions.run(deferred);
        } catch (Throwable t) {
            throw new ChunkReadFailure(pos, data(), t);
        }
        return chunk;
    }
}
