package fr.eriniumgroup.eriperf.compare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** Petit monde sur disque, écrit avec l'écrivain de fichiers région du jeu. */
final class TestWorld {
    /** Rectangle des essais : deux chunks, dans deux fichiers région différents. */
    static final Area AREA = new Area(-1, 0, 0, 0);

    final Path root;

    TestWorld(Path root) throws IOException {
        this.root = root;
        Files.createDirectories(root);
    }

    /** Monde dont les deux chunks du rectangle sont identiques d'un appel à l'autre, sauf ce que change l'argument. */
    static TestWorld standard(Path root, Consumer<List<TestChunk>> change) throws IOException {
        TestWorld world = new TestWorld(root);
        List<TestChunk> chunks = List.of(new TestChunk(-1, 0), new TestChunk(0, 0));
        change.accept(chunks);
        for (TestChunk chunk : chunks) world.put(chunk);
        return world;
    }

    static TestWorld standard(Path root) throws IOException {
        return standard(root, chunks -> {
        });
    }

    TestWorld put(TestChunk chunk) throws IOException {
        return put("", chunk);
    }

    TestWorld put(String dimensionFolder, TestChunk chunk) throws IOException {
        write(root.resolve(dimensionFolder).resolve("region"), chunk.x, chunk.z, chunk.toNbt());
        return this;
    }

    TestWorld putEntities(int x, int z, List<CompoundTag> entities) throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", 3465);
        tag.putIntArray("Position", new int[]{x, z});
        ListTag list = new ListTag();
        list.addAll(entities);
        tag.put("Entities", list);
        write(root.resolve("entities"), x, z, tag);
        return this;
    }

    private static void write(Path folder, int x, int z, CompoundTag tag) throws IOException {
        Files.createDirectories(folder);
        Path file = folder.resolve("r." + (x >> 5) + "." + (z >> 5) + ".mca");
        try (RegionFile region = new RegionFile(file, folder, false);
             DataOutputStream out = region.getChunkDataOutputStream(new ChunkPos(x, z))) {
            NbtIo.write(tag, out);
        }
    }
}
