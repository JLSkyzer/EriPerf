package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** A saved chunk that could not be turned back into game objects. */
public final class ChunkReadFailure extends RuntimeException {
    /** What the chunk was built from, when it could be read at all. */
    @Nullable
    public final transient CompoundTag data;

    public ChunkReadFailure(ChunkPos pos, @Nullable CompoundTag data, Throwable cause) {
        super("Couldn't load chunk " + pos, cause);
        this.data = data;
    }

    /** This failure inside what a future hands over, or null when the error is something else. */
    @Nullable
    public static ChunkReadFailure find(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ChunkReadFailure failure) {
                return failure;
            }
        }
        return null;
    }
}
