package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class UnreadableChunksTest {
    @TempDir
    Path folder;

    @Test
    void keepsTheDataAndNeverReplacesAnEarlierCopy() throws IOException {
        CompoundTag first = new CompoundTag();
        first.putString("Status", "full");
        CompoundTag second = new CompoundTag();
        second.putString("Status", "noise");
        Path a = UnreadableChunks.keep(folder.resolve("new"), new ChunkPos(-3, 7), first);
        Path b = UnreadableChunks.keep(folder.resolve("new"), new ChunkPos(-3, 7), second);
        assertEquals("c.-3.7.nbt", a.getFileName().toString());
        assertNotEquals(a, b);
        assertEquals(first, NbtIo.readCompressed(a.toFile()));
        assertEquals(second, NbtIo.readCompressed(b.toFile()));
    }
}
