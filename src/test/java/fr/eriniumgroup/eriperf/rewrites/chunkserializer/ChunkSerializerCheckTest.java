package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class ChunkSerializerCheckTest {
    @Test
    void namesTheFieldThatDiffersDeepInTheChunk() {
        assertEquals("/sections/0/data/1: 2 against 3",
                ChunkSerializerCheck.firstDifference("", chunk(2), chunk(3)));
    }

    private static CompoundTag chunk(long second) {
        CompoundTag section = new CompoundTag();
        section.putLongArray("data", new long[] {1, second});
        ListTag sections = new ListTag();
        sections.add(section);
        CompoundTag chunk = new CompoundTag();
        chunk.put("sections", sections);
        return chunk;
    }
}
