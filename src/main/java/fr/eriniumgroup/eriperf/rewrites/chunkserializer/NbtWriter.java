/*
 * Ported from C2ME (c2me-rewrites-chunk-serializer), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import net.minecraft.nbt.Tag;

import java.io.ByteArrayOutputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Writes the bytes {@code NbtIo} would write for a compound, without building the compound. Every name is taken already
 * encoded ({@link #name}), so that the fixed ones are encoded once. The root compound is opened by the constructor and
 * closed by {@link #toByteArray}. C2ME writes into memory of its own through {@code Unsafe}; this one uses an array.
 */
public final class NbtWriter {
    private static final VarHandle SHORT = MethodHandles.byteArrayViewVarHandle(short[].class, ByteOrder.BIG_ENDIAN);
    private static final VarHandle INT = MethodHandles.byteArrayViewVarHandle(int[].class, ByteOrder.BIG_ENDIAN);
    private static final VarHandle LONG = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.BIG_ENDIAN);

    private byte[] buffer = new byte[64 * 1024];
    private int size;
    private DataOutput tags;

    public NbtWriter() {
        byteValue(Tag.TAG_COMPOUND);
        shortValue((short) 0);
    }

    /** A name or string as NBT stores it: two bytes of length, then modified UTF-8. */
    public static byte[] name(String text) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(text.length() + 2);
        try {
            new DataOutputStream(bytes).writeUTF(text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    // Entries of the compound being written

    public void putByte(byte[] name, byte value) {
        header(Tag.TAG_BYTE, name);
        byteValue(value);
    }

    public void putBoolean(byte[] name, boolean value) {
        putByte(name, value ? (byte) 1 : 0);
    }

    public void putInt(byte[] name, int value) {
        header(Tag.TAG_INT, name);
        intValue(value);
    }

    public void putLong(byte[] name, long value) {
        header(Tag.TAG_LONG, name);
        longValue(value);
    }

    public void putString(byte[] name, String value) {
        header(Tag.TAG_STRING, name);
        bytes(name(value));
    }

    public void putByteArray(byte[] name, byte[] value) {
        header(Tag.TAG_BYTE_ARRAY, name);
        intValue(value.length);
        bytes(value);
    }

    public void putLongArray(byte[] name, long[] value) {
        header(Tag.TAG_LONG_ARRAY, name);
        intValue(value.length);
        ensure(value.length * 8);
        for (long element : value) {
            LONG.set(this.buffer, this.size, element);
            this.size += 8;
        }
    }

    /** A tag the game built: written as it is. */
    public void putTag(byte[] name, Tag tag) {
        header(tag.getId(), name);
        putTagEntry(tag);
    }

    public void startCompound(byte[] name) {
        header(Tag.TAG_COMPOUND, name);
    }

    /** Closes a compound, either a named one or a list's. */
    public void finishCompound() {
        byteValue(Tag.TAG_END);
    }

    // Lists

    /** A list whose size is not known yet; to close with {@link #finishList} and what this returns. */
    public int startList(byte[] name, byte elementType) {
        header(Tag.TAG_LIST, name);
        byteValue(elementType);
        int sizeAt = this.size;
        intValue(0);
        return sizeAt;
    }

    public void finishList(int sizeAt, int count) {
        INT.set(this.buffer, sizeAt, count);
        if (count == 0) {
            this.buffer[sizeAt - 1] = Tag.TAG_END;
        }
    }

    public void startFixedList(byte[] name, int count, byte elementType) {
        header(Tag.TAG_LIST, name);
        startListEntry(count, elementType);
    }

    /** A list inside a list. An empty one has no element type, as the game writes it. */
    public void startListEntry(int count, byte elementType) {
        byteValue(count == 0 ? Tag.TAG_END : elementType);
        intValue(count);
    }

    public void putShortEntry(short value) {
        shortValue(value);
    }

    /** A string already encoded by {@link #name}. */
    public void putStringEntry(byte[] value) {
        bytes(value);
    }

    public void putTagEntry(Tag tag) {
        try {
            tag.write(tags());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] toByteArray() {
        byte[] result = Arrays.copyOf(this.buffer, this.size + 1);
        result[this.size] = Tag.TAG_END;
        return result;
    }

    private DataOutput tags() {
        if (this.tags == null) {
            this.tags = new DataOutputStream(new OutputStream() {
                @Override
                public void write(int value) {
                    byteValue((byte) value);
                }

                @Override
                public void write(byte[] source, int offset, int length) {
                    ensure(length);
                    System.arraycopy(source, offset, NbtWriter.this.buffer, NbtWriter.this.size, length);
                    NbtWriter.this.size += length;
                }
            });
        }
        return this.tags;
    }

    private void header(byte type, byte[] name) {
        byteValue(type);
        bytes(name);
    }

    private void ensure(int more) {
        if (this.size + more > this.buffer.length) {
            this.buffer = Arrays.copyOf(this.buffer, Math.max(this.buffer.length * 2, this.size + more));
        }
    }

    private void byteValue(byte value) {
        ensure(1);
        this.buffer[this.size++] = value;
    }

    private void shortValue(short value) {
        ensure(2);
        SHORT.set(this.buffer, this.size, value);
        this.size += 2;
    }

    private void intValue(int value) {
        ensure(4);
        INT.set(this.buffer, this.size, value);
        this.size += 4;
    }

    private void longValue(long value) {
        ensure(8);
        LONG.set(this.buffer, this.size, value);
        this.size += 8;
    }

    private void bytes(byte[] value) {
        ensure(value.length);
        System.arraycopy(value, 0, this.buffer, this.size, value.length);
        this.size += value.length;
    }
}
