package fr.eriniumgroup.eriperf.rewrites.chunkio;

import fr.eriniumgroup.eriperf.base.WorkerPool;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(60)
class StorageThreadTest {
    @TempDir
    Path dir;
    ExecutorService workers;
    StorageThread storage;

    @BeforeEach
    void open() {
        workers = WorkerPool.create(3);
        storage = new StorageThread(new FileRegions(dir, false), "test", workers, RegionFileVersion.VERSION_DEFLATE);
    }

    @AfterEach
    void shutDown() {
        storage.close().join();
        workers.shutdownNow();
    }

    private static CompoundTag chunk(int seed) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("DataVersion", 3465);
        tag.putInt("seed", seed);
        tag.putString("Status", "minecraft:full");
        tag.putLongArray("data", new long[]{seed, seed * 31L, -seed});
        return tag;
    }

    /** What a game started afterwards would read from the files. */
    private CompoundTag fromDisk(ChunkPos pos) throws IOException {
        FileRegions fresh = new FileRegions(dir, false);
        try (DataInputStream input = fresh.open(pos)) {
            return input == null ? null : NbtIo.read(input);
        } finally {
            fresh.close();
        }
    }

    /**
     * Makes the second addition to a queue of the storage thread arrive late: its caller has already looked at the
     * queue, still holding the first element, and the thread has emptied it and gone to sleep before the addition.
     */
    private void addLateTo(String queueName) throws ReflectiveOperationException {
        StorageThread thread = storage;
        CountDownLatch secondArrives = new CountDownLatch(1);
        AtomicInteger additions = new AtomicInteger();
        ConcurrentLinkedQueue<Object> queue = new ConcurrentLinkedQueue<>() {
            @Override
            public Object poll() {
                if (Thread.currentThread() == thread && additions.get() == 1) {
                    try {
                        secondArrives.await();
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                }
                return super.poll();
            }

            @Override
            public boolean add(Object element) {
                if (additions.incrementAndGet() == 2) {
                    secondArrives.countDown();
                    // unpark only cuts the spin's naps short: it does not wake Object.wait.
                    while (!(super.isEmpty() && thread.getState() == Thread.State.WAITING)) {
                        LockSupport.unpark(thread);
                    }
                }
                return super.add(element);
            }
        };
        Field field = StorageThread.class.getDeclaredField(queueName);
        field.setAccessible(true);
        field.set(thread, queue);
    }

    @Test
    void aReadQueuedAsTheThreadFallsAsleepIsStillAnswered() throws Exception {
        addLateTo("pendingReadRequests");
        CompletableFuture<CompoundTag> first = storage.getChunkData(new ChunkPos(0, 0).toLong(), null);
        CompletableFuture<CompoundTag> second = storage.getChunkData(new ChunkPos(1, 0).toLong(), null);

        first.get(5, TimeUnit.SECONDS);
        second.get(5, TimeUnit.SECONDS);
    }

    @Test
    void aFlushAskedAsTheThreadFallsAsleepStillEnds() throws Exception {
        addLateTo("pendingTasks");
        CompletableFuture<Void> first = storage.flush(false);
        CompletableFuture<Void> second = storage.flush(false);

        first.get(5, TimeUnit.SECONDS);
        second.get(5, TimeUnit.SECONDS);
    }

    @Test
    void aChunkWrittenIsReadBackAtOnceWhetherOrNotItReachedTheFile() {
        ChunkPos pos = new ChunkPos(3, -7);
        storage.setChunkData(pos.toLong(), chunk(1));

        assertEquals(chunk(1), storage.getChunkData(pos.toLong(), null).join());
    }

    @Test
    void editingTheTagGivenByAReadChangesNeitherTheNextReadNorTheFile() throws IOException {
        ChunkPos pos = new ChunkPos(-5, 12);
        storage.setChunkData(pos.toLong(), chunk(7));

        CompoundTag first = storage.getChunkData(pos.toLong(), null).join();
        first.putString("__context", "edited by the game");
        first.remove("seed");
        storage.flush(true).join();

        assertEquals(chunk(7), storage.getChunkData(pos.toLong(), null).join());
        assertEquals(chunk(7), fromDisk(pos));
    }

    @Test
    void afterAFlushAGameStartedLaterReadsTheSameChunks() throws IOException {
        List<ChunkPos> positions = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            ChunkPos pos = new ChunkPos(i * 7 - 100, 33 - i * 11);
            positions.add(pos);
            storage.setChunkData(pos.toLong(), chunk(i));
        }

        storage.flush(true).join();

        for (int i = 0; i < positions.size(); i++) {
            assertEquals(chunk(i), fromDisk(positions.get(i)), "chunk " + positions.get(i));
        }
    }

    @Test
    void readsAreAnsweredWhileEveryWorkerThreadIsBusy() throws Exception {
        ChunkPos pos = new ChunkPos(9, 9);
        storage.setChunkData(pos.toLong(), chunk(3));
        storage.flush(true).join();
        Executor busy = task -> {
        };
        StorageThread reader = new StorageThread(new FileRegions(dir, false), "reader", workers, busy,
                RegionFileVersion.VERSION_DEFLATE);
        try {
            assertEquals(chunk(3), reader.getChunkData(pos.toLong(), null).get(5, TimeUnit.SECONDS));
            CollectFields fields = new CollectFields(new FieldSelector(IntTag.TYPE, "DataVersion"));
            reader.getChunkData(pos.toLong(), fields).get(5, TimeUnit.SECONDS);
            assertEquals(3465, ((CompoundTag) fields.getResult()).getInt("DataVersion"));
        } finally {
            reader.close().join();
        }
    }

    @Test
    void theLastWriteToAChunkWins() throws IOException {
        ChunkPos pos = new ChunkPos(5, 5);
        for (int i = 0; i < 50; i++) {
            storage.setChunkData(pos.toLong(), chunk(i));
        }

        storage.flush(true).join();

        assertEquals(chunk(49), fromDisk(pos));
        assertEquals(chunk(49), storage.getChunkData(pos.toLong(), null).join());
    }

    @Test
    void writingNothingErasesTheChunk() throws IOException {
        ChunkPos pos = new ChunkPos(-1, -1);
        storage.setChunkData(pos.toLong(), chunk(7));
        storage.flush(true).join();
        assertEquals(chunk(7), fromDisk(pos));

        storage.setChunkData(pos.toLong(), (CompoundTag) null);
        storage.flush(true).join();

        assertNull(fromDisk(pos));
        assertNull(storage.getChunkData(pos.toLong(), null).join());
    }

    @Test
    void aChunkNeverWrittenReadsAsAbsent() {
        assertNull(storage.getChunkData(new ChunkPos(900, 900).toLong(), null).join());
    }

    @Test
    void rawBytesAreStoredAsTheChunkTheyEncode() throws IOException {
        ChunkPos pos = new ChunkPos(12, 12);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(chunk(12), new DataOutputStream(bytes));

        storage.setChunkData(pos.toLong(), bytes.toByteArray());
        assertEquals(chunk(12), storage.getChunkData(pos.toLong(), null).join());
        storage.flush(true).join();

        assertEquals(chunk(12), fromDisk(pos));
    }

    @Test
    void aScannerSeesTheChunkWhetherPendingOrOnDisk() throws IOException {
        ChunkPos pos = new ChunkPos(2, 2);
        storage.setChunkData(pos.toLong(), chunk(21));
        CollectFields pending = new CollectFields(new FieldSelector(IntTag.TYPE, "seed"));

        assertNull(storage.getChunkData(pos.toLong(), pending).join());
        assertEquals(21, ((CompoundTag) pending.getResult()).getInt("seed"));

        storage.flush(true).join();
        CollectFields stored = new CollectFields(new FieldSelector(IntTag.TYPE, "seed"));
        assertNull(storage.getChunkData(pos.toLong(), stored).join());
        assertEquals(21, ((CompoundTag) stored.getResult()).getInt("seed"));
    }

    @Test
    void closingWritesWhatIsPendingAndRefusesFurtherReads() throws IOException {
        for (int i = 0; i < 25; i++) {
            storage.setChunkData(new ChunkPos(i, i).toLong(), chunk(i));
        }

        storage.close().join();

        for (int i = 0; i < 25; i++) {
            assertEquals(chunk(i), fromDisk(new ChunkPos(i, i)));
        }
        CompletionException refused = assertThrows(CompletionException.class,
                () -> storage.getChunkData(new ChunkPos(0, 0).toLong(), null).join());
        assertTrue(refused.getCause() instanceof CancellationException);
    }

    @Test
    void aReadNeverAnswersWithDataOlderThanAWriteTheSameThreadMadeBefore() {
        ChunkPos pos = new ChunkPos(8, 8);
        for (int i = 0; i < 3000; i++) {
            storage.setChunkData(pos.toLong(), chunk(i));
            assertEquals(chunk(i), storage.getChunkData(pos.toLong(), null).join(), "round " + i);
        }
    }

    @Test
    void closingDoesNotWaitForTheIdleSpin() {
        storage.setChunkData(new ChunkPos(0, 0).toLong(), chunk(1));
        storage.getChunkData(new ChunkPos(0, 0).toLong(), null).join();

        assertTimeout(Duration.ofSeconds(3), () -> storage.close().join());
    }

    @Test
    void aRequestAfterAnIdlePeriodIsAnsweredWithoutWaitingForTheNapToEnd() throws Exception {
        storage.setChunkData(new ChunkPos(0, 0).toLong(), chunk(1));
        storage.getChunkData(new ChunkPos(0, 0).toLong(), null).join();
        Thread.sleep(300); // the thread is now napping between two polls

        long start = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            storage.getChunkData(new ChunkPos(0, 0).toLong(), null).join();
            Thread.sleep(50);
        }
        long waited = System.nanoTime() - start - 20 * 50_000_000L;

        assertTrue(waited < 400_000_000L, "20 reads spent " + waited / 1_000_000 + " ms waiting");
    }

    @Test
    void severalThreadsWritingAtOnceLoseNothing() throws Exception {
        int threads = 4;
        int perThread = 150;
        AtomicInteger failures = new AtomicInteger();
        AtomicReference<String> first = new AtomicReference<>();
        List<Thread> writers = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            int base = t * perThread;
            Thread writer = new Thread(() -> {
                try {
                    for (int i = 0; i < perThread; i++) {
                        int n = base + i;
                        storage.setChunkData(new ChunkPos(n % 64, n / 64).toLong(), chunk(n));
                        if (i % 10 == 0) {
                            CompoundTag read = storage.getChunkData(new ChunkPos(n % 64, n / 64).toLong(), null).join();
                            if (!chunk(n).equals(read)) {
                                first.compareAndSet(null, "chunk " + n + " read " + read);
                                failures.incrementAndGet();
                            }
                        }
                    }
                } catch (Throwable e) {
                    first.compareAndSet(null, e.toString());
                    failures.incrementAndGet();
                }
            });
            writers.add(writer);
            writer.start();
        }
        for (Thread writer : writers) {
            writer.join(30_000);
        }

        storage.flush(true).get(30, TimeUnit.SECONDS);

        assertEquals(0, failures.get(), first.get());
        for (int n = 0; n < threads * perThread; n++) {
            assertEquals(chunk(n), fromDisk(new ChunkPos(n % 64, n / 64)), "chunk " + n);
        }
    }

    @Test
    void uncompressedAndGzipChunksAreReadBackToo() throws IOException {
        for (RegionFileVersion version : new RegionFileVersion[]{RegionFileVersion.VERSION_NONE,
                RegionFileVersion.VERSION_GZIP}) {
            Path sub = dir.resolve("v" + version.getId());
            StorageThread other = new StorageThread(new FileRegions(sub, false), "test", workers, version);
            ChunkPos pos = new ChunkPos(1, 1);
            other.setChunkData(pos.toLong(), chunk(version.getId()));
            other.close().join();

            FileRegions fresh = new FileRegions(sub, false);
            try (DataInputStream input = fresh.open(pos)) {
                assertEquals(chunk(version.getId()), NbtIo.read(input));
            }
            fresh.close();
        }
    }
}
