package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Keeps the stored data of a chunk the game is about to regenerate, so that it can still be recovered. */
public final class UnreadableChunks {
    private UnreadableChunks() {
    }

    /** Writes {@code data} under {@code folder} without ever replacing an earlier copy. */
    public static Path keep(Path folder, ChunkPos pos, CompoundTag data) throws IOException {
        Files.createDirectories(folder);
        String name = "c." + pos.x + "." + pos.z;
        Path file = folder.resolve(name + ".nbt");
        for (int i = 1; Files.exists(file); i++) {
            file = folder.resolve(name + "." + i + ".nbt");
        }
        File target = file.toFile();
        NbtIo.writeCompressed(data, target);
        return file;
    }
}
