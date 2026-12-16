package fr.eriniumgroup.eriperf.rewrites.chunkio;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Region files of the game, opened directly; stands for the Mixin accessors that a plain JUnit run does not have. */
final class FileRegions implements RegionAccess {
    private final Path directory;
    private final boolean sync;
    private final Map<Long, RegionFile> open = new HashMap<>();
    private final Method write;

    FileRegions(Path directory, boolean sync) {
        this.directory = directory;
        this.sync = sync;
        try {
            this.write = RegionFile.class.getDeclaredMethod("write", ChunkPos.class, ByteBuffer.class);
            this.write.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    private RegionFile region(ChunkPos pos) throws IOException {
        Files.createDirectories(directory);
        long key = ChunkPos.asLong(pos.getRegionX(), pos.getRegionZ());
        RegionFile file = open.get(key);
        if (file == null) {
            Path path = directory.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
            file = new RegionFile(path, directory, sync);
            open.put(key, file);
        }
        return file;
    }

    @Override
    public DataInputStream open(ChunkPos pos) throws IOException {
        return region(pos).getChunkDataInputStream(pos);
    }

    @Override
    public void write(ChunkPos pos, ByteBuffer data) throws IOException {
        try {
            write.invoke(region(pos), pos, data);
        } catch (ReflectiveOperationException e) {
            throw new IOException(e);
        }
    }

    @Override
    public void delete(ChunkPos pos) throws IOException {
        region(pos).clear(pos);
    }

    @Override
    public void flush() throws IOException {
        for (RegionFile file : open.values()) {
            file.flush();
        }
    }

    @Override
    public void close() throws IOException {
        for (RegionFile file : open.values()) {
            file.close();
        }
        open.clear();
    }
}
