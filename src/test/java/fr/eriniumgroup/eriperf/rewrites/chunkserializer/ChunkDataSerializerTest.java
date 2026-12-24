package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import static fr.eriniumgroup.eriperf.rewrites.chunkserializer.NbtWriter.name;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

class ChunkDataSerializerTest {
    @Test
    void aCapabilityTagThatCannotBeWrittenStopsTheSaveInsteadOfCuttingTheChunk() {
        CompoundTag capabilities = new CompoundTag();
        capabilities.putInt("k".repeat(70_000), 1);

        assertThrows(UncheckedIOException.class,
                () -> ChunkDataSerializer.capabilities(new NbtWriter(), () -> capabilities));
    }

    @Test
    void aProviderThatThrowsLosesOnlyItsOwnData() throws IOException {
        NbtWriter writer = new NbtWriter();

        ChunkDataSerializer.capabilities(writer, () -> {
            throw new IllegalStateException("broken mod");
        });
        writer.putInt(name("after"), 1);

        CompoundTag read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(writer.toByteArray())));
        assertEquals(1, read.getInt("after"));
        assertFalse(read.contains("ForgeCaps"));
    }
}
