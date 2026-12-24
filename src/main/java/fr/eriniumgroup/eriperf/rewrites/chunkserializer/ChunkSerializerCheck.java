package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveSnapshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * {@code rewriteschunkserializer.verify}: serializes each saved chunk both ways and compares what the game would read
 * back. The game's way runs on the server thread, from the copy when a worker saved the chunk; the bytes compared are
 * then the worker's own. The times are those of the chunks written both ways on the server thread, where the game's tag
 * is turned into bytes later, on the storage thread.
 */
public final class ChunkSerializerCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int compared;
    private static int different;
    private static int unstable;
    private static boolean listening;
    private static int savedAsBytes;
    private static int savedOffThread;
    private static long gameNanos;
    private static long bytesNanos;

    private ChunkSerializerCheck() {
    }

    /**
     * A failure of the check itself is logged: the game's save goes on.
     *
     * @param snapshot the copy the chunk is being saved from, or null when it is saved from itself
     * @param written  the bytes a worker already wrote from that copy, or null to write them here
     */
    public static void compare(ServerLevel level, ChunkAccess chunk, @Nullable SaveSnapshot snapshot,
                               byte @Nullable [] written) {
        if (!listening) {
            listening = true;
            MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> summary());
        }
        try {
            compareBoth(level, chunk, snapshot, written);
        } catch (RuntimeException e) {
            different++;
            LOGGER.error("EriPerf: chunk serializer check: chunk {} could not be compared", chunk.getPos(), e);
        }
    }

    private static void compareBoth(ServerLevel level, ChunkAccess chunk, @Nullable SaveSnapshot snapshot,
                                    byte @Nullable [] written) {
        Supplier<CompoundTag> gameWay = snapshot == null ? () -> ChunkSerializer.write(level, chunk)
                : () -> snapshot.apply(() -> ChunkSerializer.write(level, chunk));
        byte[] bytes = written;
        CompoundTag game;
        if (bytes != null) {
            game = gameWay.get();
        } else {
            // Each way goes first in turn, so that neither always finds the caches warmed by the other.
            boolean bytesFirst = (compared & 1) != 0;
            long start = System.nanoTime();
            bytes = bytesFirst ? ChunkDataSerializer.write(level, chunk, snapshot) : null;
            long middle = System.nanoTime();
            game = gameWay.get();
            long end = System.nanoTime();
            if (bytes == null) {
                bytes = ChunkDataSerializer.write(level, chunk, snapshot);
                bytesNanos += System.nanoTime() - end;
            } else {
                bytesNanos += middle - start;
            }
            gameNanos += end - middle;
        }
        compared++;

        CompoundTag back = read(bytes);
        if (!back.equals(game)) {
            // The chunk may have changed in between: writing it the first time turns a pending block entity into a
            // real one, which reorders the list, and another thread may be working on it. Once more, both ways.
            CompoundTag again = gameWay.get();
            CompoundTag backAgain = read(ChunkDataSerializer.write(level, chunk, snapshot));
            if (backAgain.equals(again)) {
                if (++unstable <= 20) {
                    LOGGER.info("EriPerf: chunk serializer check: chunk {} ({}) changed between the two ways, same on a "
                            + "second try: {}", chunk.getPos(), chunk.getStatus(), firstDifference("", game, back));
                }
            } else if (++different <= 20) {
                LOGGER.error("EriPerf: chunk serializer check: chunk {} ({}) differs: {}", chunk.getPos(),
                        chunk.getStatus(), firstDifference("", again, backAgain));
            }
        }
        if (compared % 1000 == 0) {
            summary();
        }
    }

    private static CompoundTag read(byte[] bytes) {
        try {
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The first field that differs, as the game's value then the bytes' one. */
    static String firstDifference(String path, Tag game, Tag bytes) {
        if (game instanceof CompoundTag first && bytes instanceof CompoundTag second) {
            Set<String> keys = new TreeSet<>(first.getAllKeys());
            keys.addAll(second.getAllKeys());
            for (String key : keys) {
                if (!Objects.equals(first.get(key), second.get(key))) {
                    return firstDifference(path + "/" + key, first.get(key), second.get(key));
                }
            }
        } else if (game instanceof ListTag first && bytes instanceof ListTag second) {
            for (int i = 0; i < Math.min(first.size(), second.size()); i++) {
                if (!first.get(i).equals(second.get(i))) {
                    return firstDifference(path + "/" + i, first.get(i), second.get(i));
                }
            }
            if (first.size() != second.size()) {
                return path + ": " + first.size() + " entries against " + second.size();
            }
        } else if (game instanceof LongArrayTag first && bytes instanceof LongArrayTag second
                && first.size() == second.size()) {
            for (int i = 0; i < first.size(); i++) {
                if (first.getAsLongArray()[i] != second.getAsLongArray()[i]) {
                    return path + "/" + i + ": " + first.getAsLongArray()[i] + " against " + second.getAsLongArray()[i];
                }
            }
        }
        return path + ": " + cut(game) + " against " + cut(bytes);
    }

    /** For the summary: a chunk really went to the storage thread as bytes. */
    public static void countSavedAsBytes(boolean offThread) {
        savedAsBytes++;
        if (offThread) {
            savedOffThread++;
        }
    }

    private static String cut(Tag tag) {
        String text = String.valueOf(tag);
        return text.length() > 200 ? text.substring(0, 200) : text;
    }

    private static void summary() {
        if (compared > 0) {
            LOGGER.info("EriPerf: chunk serializer check: {} compared, {} different, {} saved as bytes ({} of them off the "
                    + "server thread), {} changed while being compared; server thread: game {} ms, bytes {} ms", compared,
                    different, savedAsBytes, savedOffThread, unstable, gameNanos / 1_000_000, bytesNanos / 1_000_000);
        }
    }
}
