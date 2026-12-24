package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

import static fr.eriniumgroup.eriperf.rewrites.chunkserializer.NbtWriter.name;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the writer writes must be what the game reads back. */
class NbtWriterTest {
    private static CompoundTag read(NbtWriter writer) throws IOException {
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(writer.toByteArray())));
    }

    @Test
    void valuesAndArraysComeBackAsTheGameWouldHaveStoredThem() throws IOException {
        NbtWriter writer = new NbtWriter();
        writer.putByte(name("b"), (byte) -3);
        writer.putBoolean(name("flag"), true);
        writer.putInt(name("i"), Integer.MIN_VALUE);
        writer.putLong(name("l"), Long.MAX_VALUE);
        writer.putString(name("s"), "é\u0000 𝄞");
        writer.putByteArray(name("ba"), new byte[] {1, -1});
        writer.putLongArray(name("la"), new long[] {0L, -1L, Long.MIN_VALUE});
        writer.startCompound(name("c"));
        writer.putInt(name("inner"), 7);
        writer.finishCompound();

        CompoundTag expected = new CompoundTag();
        expected.putByte("b", (byte) -3);
        expected.putBoolean("flag", true);
        expected.putInt("i", Integer.MIN_VALUE);
        expected.putLong("l", Long.MAX_VALUE);
        expected.putString("s", "é\u0000 𝄞");
        expected.putByteArray("ba", new byte[] {1, -1});
        expected.putLongArray("la", new long[] {0L, -1L, Long.MIN_VALUE});
        CompoundTag inner = new CompoundTag();
        inner.putInt("inner", 7);
        expected.put("c", inner);
        assertEquals(expected, read(writer));
    }

    @Test
    void listsOfUnknownAndKnownSizeAreRead() throws IOException {
        NbtWriter writer = new NbtWriter();
        int sections = writer.startList(name("sections"), Tag.TAG_COMPOUND);
        writer.putInt(name("Y"), 0);
        writer.finishCompound();
        writer.putInt(name("Y"), 1);
        writer.finishCompound();
        writer.finishList(sections, 2);
        int nothing = writer.startList(name("nothing"), Tag.TAG_COMPOUND);
        writer.finishList(nothing, 0);
        writer.startFixedList(name("offsets"), 2, Tag.TAG_LIST);
        writer.startListEntry(2, Tag.TAG_SHORT);
        writer.putShortEntry((short) 5);
        writer.putShortEntry((short) -5);
        writer.startListEntry(0, Tag.TAG_SHORT);
        writer.startFixedList(name("palette"), 1, Tag.TAG_STRING);
        writer.putStringEntry(name("minecraft:plains"));
        writer.startFixedList(name("none"), 0, Tag.TAG_STRING);

        CompoundTag expected = new CompoundTag();
        ListTag list = new ListTag();
        for (int y = 0; y < 2; y++) {
            CompoundTag section = new CompoundTag();
            section.putInt("Y", y);
            list.add(section);
        }
        expected.put("sections", list);
        expected.put("nothing", new ListTag());
        ListTag offsets = new ListTag();
        ListTag first = new ListTag();
        first.add(ShortTag.valueOf((short) 5));
        first.add(ShortTag.valueOf((short) -5));
        offsets.add(first);
        offsets.add(new ListTag());
        expected.put("offsets", offsets);
        ListTag palette = new ListTag();
        palette.add(StringTag.valueOf("minecraft:plains"));
        expected.put("palette", palette);
        expected.put("none", new ListTag());
        CompoundTag written = read(writer);
        assertEquals(expected, written);
        // The game writes an empty list without an element type.
        assertEquals(Tag.TAG_END, ((ListTag) written.get("nothing")).getElementType());
    }

    @Test
    void tagsOfTheGameAreWrittenAsTheyAreAndTheBufferGrows() throws IOException {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.put("Items", new ListTag());
        byte[] large = new byte[200_000];
        large[199_999] = 9;

        NbtWriter writer = new NbtWriter();
        writer.putTag(name("one"), tag);
        writer.startFixedList(name("many"), 2, Tag.TAG_COMPOUND);
        writer.putTagEntry(tag);
        writer.putTagEntry(tag);
        writer.putByteArray(name("large"), large);

        CompoundTag expected = new CompoundTag();
        expected.put("one", tag);
        ListTag many = new ListTag();
        many.add(tag.copy());
        many.add(tag.copy());
        expected.put("many", many);
        expected.putByteArray("large", large);
        assertEquals(expected, read(writer));
    }
}
