package fr.eriniumgroup.eriperf.rewrites.chunkio;

import net.minecraft.world.level.ChunkPos;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * What the storage thread needs from the game's region files. The game's own class cannot be called from outside its
 * package, so the real one goes through Mixin accessors ({@link GameRegions}); the tests use plain region files.
 */
interface RegionAccess {
    /** The chunk's data already decompressed, or {@code null} when the region holds no such chunk. */
    DataInputStream open(ChunkPos pos) throws IOException;

    /** Stores data laid out as {@code [length][version][compressed bytes]}, the way the game's chunk buffer does. */
    void write(ChunkPos pos, ByteBuffer data) throws IOException;

    void delete(ChunkPos pos) throws IOException;

    /** Pushes everything to the files. */
    void flush() throws IOException;

    void close() throws IOException;
}
