/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.rewrites.chunkio;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.longs.Long2ReferenceLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StreamTagVisitor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

/**
 * The thread that owns one storage directory (chunks, points of interest or entities). Requests are queued from any
 * thread; reading and writing the region files happens here, while compressing and decompressing the NBT is handed to
 * the worker pool. A chunk waiting to be written is served from memory, so a read always sees the last write.
 *
 * <p>Differences from C2ME's {@code C2MEStorageThread}: the cache holds Mojang's {@link Either} instead of asyncutil's,
 * the region files come through {@link RegionAccess}, and the compression is a constructor argument. Two behaviours
 * are corrected: a read takes in the writes queued before it (C2ME could answer with older data), and the idle
 * spin-wait notices a close and is woken by {@link LockSupport#unpark} (on Windows it napped for seconds).
 */
final class StorageThread extends Thread {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf storage");
    private static final AtomicLong SERIAL = new AtomicLong(0);

    private final AtomicBoolean closing = new AtomicBoolean(false);
    private final CompletableFuture<Void> closeFuture = new CompletableFuture<>();

    private final RegionAccess regions;
    private final Executor parsers;
    private final Executor workers;
    private final RegionFileVersion version;
    private final Long2ReferenceLinkedOpenHashMap<Either<CompoundTag, byte[]>> writeBacklog = new Long2ReferenceLinkedOpenHashMap<>();
    private final Long2ReferenceLinkedOpenHashMap<Either<CompoundTag, byte[]>> cache = new Long2ReferenceLinkedOpenHashMap<>();
    private final ConcurrentLinkedQueue<ReadRequest> pendingReadRequests = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<WriteRequest> pendingWriteRequests = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Runnable> pendingTasks = new ConcurrentLinkedQueue<>();
    private final Executor executor = command -> {
        if (Thread.currentThread() == this) {
            command.run();
        } else {
            final boolean empty = pendingTasks.isEmpty();
            pendingTasks.add(command);
            if (empty) this.wakeUp();
        }
    };
    private final ObjectArraySet<CompletableFuture<Void>> writeFutures = new ObjectArraySet<>();
    private final Object sync = new Object();

    StorageThread(RegionAccess regions, String name, Executor workers, RegionFileVersion version) {
        this(regions, name, workers, workers, version);
    }

    StorageThread(RegionAccess regions, String name, Executor parsers, Executor workers, RegionFileVersion version) {
        this.regions = regions;
        this.parsers = parsers;
        this.workers = workers;
        this.version = version;
        this.setName("EriPerf storage #%d (%s)".formatted(SERIAL.incrementAndGet(), name));
        this.setDaemon(true);
        this.setUncaughtExceptionHandler((t, e) -> LOGGER.error("Thread %s died".formatted(t), e));
        this.start();
    }

    @Override
    public void run() {
        try {
            loop();
        } catch (Throwable t) {
            // Without this, a dead thread would leave close() waiting for ever and every read unanswered.
            LOGGER.error("Storage thread {} failed, closing it", this, t);
            this.closing.set(true);
            try {
                this.regions.close();
            } catch (Throwable ignored) {
            }
            this.closeFuture.complete(null);
        }
    }

    private void loop() {
        main_loop:
        while (true) {
            boolean hasWork = false;
            hasWork |= pollTasks();

            runWriteFutureGC();

            if (!hasWork) {
                if (this.closing.get()) {
                    flush0(true);
                    try {
                        this.regions.close();
                    } catch (Throwable t) {
                        LOGGER.error("Error closing storage", t);
                    }
                    this.closeFuture.complete(null);
                    break;
                } else {
                    // attempt to spin-wait before sleeping
                    if (!pollTasks()) {
                        Thread.interrupted(); // clear interrupt flag
                        for (int i = 0; i < 5000; i++) {
                            if (pollTasks() || this.closing.get()) continue main_loop;
                            LockSupport.parkNanos("Spin-waiting for tasks", 10_000); // 100us
                        }
                    }
                    synchronized (sync) {
                        if (this.hasPendingTasks() || this.closing.get()) continue main_loop;
                        try {
                            sync.wait();
                        } catch (InterruptedException ignored) {
                        }
                    }
                }
            }
        }
        LOGGER.info("Storage thread {} stopped", this);
    }

    private boolean pollTasks() {
        boolean hasWork = false;
        hasWork = handleTasks() || hasWork;
        hasWork = handlePendingWrites() || hasWork;
        hasWork = handlePendingReads() || hasWork;
        hasWork = writeBacklog() || hasWork;
        return hasWork;
    }

    private boolean hasPendingTasks() {
        return !this.pendingTasks.isEmpty() || !this.pendingReadRequests.isEmpty() || !this.pendingWriteRequests.isEmpty() || !this.writeBacklog.isEmpty();
    }

    private void wakeUp() {
        synchronized (sync) {
            sync.notifyAll();
        }
        // The spin-wait above sleeps in parkNanos, which Windows rounds up to a millisecond or more: without this,
        // a request waits for the end of the nap and a close for the end of all 5000 of them.
        LockSupport.unpark(this);
    }

    /**
     * Read chunk data from storage
     *
     * @param pos     target pos
     * @param scanner if null then ignored, if non-null then used and produce null future
     * @return future
     */
    CompletableFuture<CompoundTag> getChunkData(long pos, @Nullable StreamTagVisitor scanner) {
        final CompletableFuture<CompoundTag> future = new CompletableFuture<>();
        if (this.closing.get()) {
            future.completeExceptionally(new CancellationException());
            return future.thenApply(Function.identity());
        }
        final boolean empty = this.pendingReadRequests.isEmpty();
        this.pendingReadRequests.add(new ReadRequest(pos, future, scanner));
        if (empty) this.wakeUp();
        future.thenApply(Function.identity()).orTimeout(60, TimeUnit.SECONDS).exceptionally(throwable -> {
            if (throwable instanceof TimeoutException) {
                LOGGER.warn("Chunk read at pos {} took too long (> 1min)", new ChunkPos(pos));
            }
            return null;
        });
        return future
                .thenApply(Function.identity());
    }

    void setChunkData(long pos, @Nullable CompoundTag nbt) {
        final boolean empty = this.pendingWriteRequests.isEmpty();
        this.pendingWriteRequests.add(new WriteRequest(pos, nbt != null ? Either.left(nbt) : null));
        if (empty) this.wakeUp();
    }

    void setChunkData(long pos, @Nullable byte[] data) {
        final boolean empty = this.pendingWriteRequests.isEmpty();
        this.pendingWriteRequests.add(new WriteRequest(pos, data != null ? Either.right(data) : null));
        if (empty) this.wakeUp();
    }

    CompletableFuture<Void> flush(boolean sync) {
        return CompletableFuture.runAsync(() -> flush0(sync), this.executor);
    }

    private void flush0(boolean sync) {
        try {
            while (true) {
                runWriteFutureGC();
                if (handleTasks()) continue;
                if (handlePendingReads()) continue;
                if (handlePendingWrites()) continue;
                if (writeBacklog()) continue;

                break;
            }
            flushBacklog();
            if (sync) this.regions.flush();
        } catch (Throwable t) {
            LOGGER.error("Error flushing storage", t);
        }
    }

    CompletableFuture<Void> close() {
        this.closing.set(true);
        this.wakeUp();
        return this.closeFuture.thenApply(Function.identity());
    }

    private boolean handleTasks() {
        boolean hasWork = false;
        Runnable runnable;
        while ((runnable = this.pendingTasks.poll()) != null) {
            hasWork = true;
            try {
                runnable.run();
            } catch (Throwable t) {
                LOGGER.error("Error while executing task", t);
            }
        }
        return hasWork;
    }

    private boolean handlePendingWrites() {
        boolean hasWork = false;
        WriteRequest writeRequest;
        while ((writeRequest = this.pendingWriteRequests.poll()) != null) {
            hasWork = true;
            this.cache.put(writeRequest.pos, writeRequest.nbt);
            this.writeBacklog.put(writeRequest.pos, writeRequest.nbt);
        }
        return hasWork;
    }

    private boolean handlePendingReads() {
        boolean hasWork = false;
        while (!pendingReadRequests.isEmpty()) {
            ReadRequest readRequest = this.pendingReadRequests.poll();
            hasWork = true;
            assert readRequest != null;
            // A write queued before this read, by the same caller, may still sit in its own queue: take it in first,
            // or the read would answer with the data from before it.
            handlePendingWrites();
            final long pos = readRequest.pos;
            final CompletableFuture<CompoundTag> future = readRequest.future;
            final StreamTagVisitor scanner = readRequest.scanner;
            if (this.cache.containsKey(pos)) {
                final Either<CompoundTag, byte[]> cached = this.cache.get(pos);
                if (cached == null) {
                    future.complete(null);
                } else if (cached.left().isPresent()) {
                    if (scanner != null) {
                        this.parsers.execute(() -> {
                            try {
                                cached.left().get().acceptAsRoot(scanner);
                                future.complete(null);
                            } catch (Throwable t) {
                                future.completeExceptionally(t);
                            }
                        });
                    } else {
                        // A copy, as the game's own writer hands out: the caller (ChunkStorage.upgradeChunkTag) edits the tag
                        // it gets while a worker may still be serializing the pending one.
                        future.complete(cached.left().get().copy());
                    }
                } else {
                    CompletableFuture.supplyAsync(() -> {
                                try {
                                    final DataInputStream input = new DataInputStream(new ByteArrayInputStream(cached.right().get()));
                                    if (scanner != null) {
                                        NbtIo.parse(input, scanner);
                                        return null;
                                    } else {
                                        return NbtIo.read(input);
                                    }
                                } catch (IOException e) {
                                    throw new java.io.UncheckedIOException(e);
                                }
                            }, this.parsers)
                            .thenAccept(future::complete)
                            .exceptionally(throwable -> {
                                future.completeExceptionally(unwrap(throwable));
                                return null;
                            });
                }
                continue;
            }
            scheduleChunkRead(pos, future, scanner);
        }
        return hasWork;
    }

    private boolean writeBacklog() {
        if (!this.writeBacklog.isEmpty()) {
            final long pos = this.writeBacklog.firstLongKey();
            final Either<CompoundTag, byte[]> nbt = this.writeBacklog.removeFirst();
            writeChunk(pos, nbt);
            return true;
        }
        return false;
    }

    private void runWriteFutureGC() {
        this.writeFutures.removeIf(CompletableFuture::isDone);
    }

    private void flushBacklog() {
        while (!this.writeFutures.isEmpty()) {
            while (writeBacklog()) ;
            runWriteFutureGC();
            final CompletableFuture<Void> allFuture = CompletableFuture.allOf(this.writeFutures.stream()
                    .map(future -> future.exceptionally(unused -> null))
                    .distinct()
                    .toArray(CompletableFuture[]::new));
            while (!allFuture.isDone()) {
                handleTasks();
            }
            runWriteFutureGC();
        }
    }

    private void scheduleChunkRead(long pos, CompletableFuture<CompoundTag> future, @Nullable StreamTagVisitor scanner) {
        try {
            final ChunkPos pos1 = new ChunkPos(pos);
            final DataInputStream chunkInputStream = this.regions.open(pos1);
            if (chunkInputStream == null) {
                future.complete(null);
                return;
            }
            CompletableFuture.supplyAsync(() -> {
                try {
                    try (DataInputStream inputStream = chunkInputStream) {
                        if (scanner != null) {
                            NbtIo.parse(inputStream, scanner);
                            return null;
                        } else {
                            return NbtIo.read(inputStream);
                        }
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }, this.parsers).handle((compound, throwable) -> {
                if (throwable != null) future.completeExceptionally(unwrap(throwable));
                else future.complete(compound);
                return null;
            });
        } catch (Throwable t) {
            future.completeExceptionally(t);
        }
    }

    /** The game's reader fails with the {@code IOException} itself, which callers (and its logs) expect to see. */
    private static Throwable unwrap(Throwable throwable) {
        Throwable cause = throwable instanceof java.util.concurrent.CompletionException && throwable.getCause() != null
                ? throwable.getCause() : throwable;
        return cause instanceof java.io.UncheckedIOException unchecked ? unchecked.getCause() : cause;
    }

    private void writeChunk(long pos, @Nullable Either<CompoundTag, byte[]> nbt) {
        if (nbt == null) {
            if (this.cache.get(pos) == null) {
                try {
                    this.regions.delete(new ChunkPos(pos));
                    this.cache.remove(pos);
                } catch (Throwable t) {
                    // Kept in the cache (as a null), so reads still see the deletion; like the game's writer, no retry.
                    LOGGER.error("Error erasing chunk %s".formatted(new ChunkPos(pos)), t);
                }
            }
        } else {
            final CompletableFuture<Void> future = CompletableFuture.supplyAsync(() -> {
                try {
                    final RawByteArrayOutputStream out = new RawByteArrayOutputStream(8096);
                    // TODO [VanillaCopy] RegionFile.ChunkBuffer
                    out.write(0);
                    out.write(0);
                    out.write(0);
                    out.write(0);
                    out.write(this.version.getId());
                    try (DataOutputStream dataOutputStream = new DataOutputStream(this.version.wrap(out))) {
                        if (nbt.left().isPresent()) {
                            NbtIo.write(nbt.left().get(), dataOutputStream);
                        } else {
                            dataOutputStream.write(nbt.right().get());
                        }
                    }
                    return out;
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }, this.workers).thenAcceptAsync(bytes -> {
                if (nbt == this.cache.get(pos)) { // only write if match to avoid overwrites
                    try {
                        final ChunkPos pos1 = new ChunkPos(pos);
                        ByteBuffer byteBuffer = bytes.asByteBuffer();
                        // TODO [VanillaCopy] RegionFile.ChunkBuffer
                        byteBuffer.putInt(0, bytes.size() - 5 + 1);
                        this.regions.write(pos1, byteBuffer);
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                    this.cache.remove(pos);
                }
            }, this.executor).handleAsync((unused, throwable) -> {
                if (throwable != null) LOGGER.error("Error writing chunk %s".formatted(new ChunkPos(pos)), throwable);
                // TODO error retry

                return null;
            }, this.executor);
            this.writeFutures.add(future);
        }
    }

    /** {@code ByteArrayOutputStream} that lends its buffer instead of copying it. */
    private static final class RawByteArrayOutputStream extends ByteArrayOutputStream {
        RawByteArrayOutputStream(int size) {
            super(size);
        }

        ByteBuffer asByteBuffer() {
            return ByteBuffer.wrap(this.buf, 0, this.count);
        }
    }

    private record ReadRequest(long pos, CompletableFuture<CompoundTag> future, @Nullable StreamTagVisitor scanner) {
    }

    private record WriteRequest(long pos, Either<CompoundTag, byte[]> nbt) {
    }
}
