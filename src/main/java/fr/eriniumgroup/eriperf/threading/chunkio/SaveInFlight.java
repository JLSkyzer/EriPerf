package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * A chunk being serialized off the server thread: what was copied of it, the data once it is there, what must happen
 * after it is written, and whoever waits for it. Server thread only, but for the future and what the worker writes
 * before the server thread is told it is done.
 */
public final class SaveInFlight {
    public final CompletableFuture<Void> done = new CompletableFuture<>();
    @Nullable
    public final ChunkAccess chunk;
    @Nullable
    public final SaveSnapshot snapshot;
    /** The game's tag, from the worker. Null until it is done, if it failed, and if it wrote bytes instead. */
    @Nullable
    public CompoundTag data;
    /** The chunk already written as bytes by the worker (rewrites-chunk-serializer), or null. */
    @Nullable
    public byte[] bytes;
    private final List<Runnable> after = new ArrayList<>(1);
    private Consumer<Throwable> onFailure = error -> {
    };

    public SaveInFlight(@Nullable ChunkAccess chunk, @Nullable SaveSnapshot snapshot) {
        this.chunk = chunk;
        this.snapshot = snapshot;
    }

    /** Runs this once the chunk is written. */
    public void after(Runnable action) {
        after.add(action);
    }

    public void onFailure(Consumer<Throwable> report) {
        this.onFailure = report;
    }

    /** Frees whoever waits, then runs what was delayed: that code may ask for the chunk again. */
    public void finish() {
        done.complete(null);
        for (Runnable action : after) {
            try {
                action.run();
            } catch (Throwable t) {
                onFailure.accept(t);
            }
        }
    }
}
