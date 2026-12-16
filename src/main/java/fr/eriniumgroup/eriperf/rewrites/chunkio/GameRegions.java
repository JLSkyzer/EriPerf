/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.rewrites.chunkio;

import fr.eriniumgroup.eriperf.mixin.rewriteschunkio.RegionFileAccess;
import fr.eriniumgroup.eriperf.mixin.rewriteschunkio.RegionFileStorageAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;

/** The game's own region file storage (it caches the open files, makes the folder and names them), used from one thread. */
final class GameRegions implements RegionAccess {
    private final RegionFileStorage storage;

    GameRegions(Path directory, boolean sync) {
        this.storage = new RegionFileStorage(directory, sync);
    }

    private RegionFile region(ChunkPos pos) throws IOException {
        return ((RegionFileStorageAccess) (Object) this.storage).eriperf$getRegionFile(pos);
    }

    @Override
    public DataInputStream open(ChunkPos pos) throws IOException {
        return region(pos).getChunkDataInputStream(pos);
    }

    @Override
    public void write(ChunkPos pos, ByteBuffer data) throws IOException {
        ((RegionFileAccess) (Object) region(pos)).eriperf$write(pos, data);
    }

    @Override
    public void delete(ChunkPos pos) throws IOException {
        region(pos).clear(pos);
    }

    @Override
    public void flush() throws IOException {
        this.storage.flush();
    }

    @Override
    public void close() throws IOException {
        this.storage.close();
    }
}
