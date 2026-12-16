package fr.eriniumgroup.eriperf.fixes.chunkio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SynchronizedCodecTest {
    /** A codec that records how many threads are inside it at once. */
    private static final class Probe implements Codec<Integer> {
        final AtomicInteger inside = new AtomicInteger();
        final AtomicInteger most = new AtomicInteger();

        private void enter() throws InterruptedException {
            int now = inside.incrementAndGet();
            most.accumulateAndGet(now, Math::max);
            Thread.sleep(5);
            inside.decrementAndGet();
        }

        @Override
        public <T> DataResult<Pair<Integer, T>> decode(DynamicOps<T> ops, T input) {
            try {
                enter();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Codec.INT.decode(ops, input);
        }

        @Override
        public <T> DataResult<T> encode(Integer input, DynamicOps<T> ops, T prefix) {
            try {
                enter();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Codec.INT.encode(input, ops, prefix);
        }
    }

    @Test
    void givesTheDelegatesResults() {
        Codec<Integer> codec = new SynchronizedCodec<>(Codec.INT);
        JsonElement json = codec.encodeStart(JsonOps.INSTANCE, 42).result().orElseThrow();
        assertEquals(new JsonPrimitive(42), json);
        assertEquals(42, codec.parse(JsonOps.INSTANCE, json).result().orElseThrow());
    }

    @Test
    void neverLetsTwoThreadsIntoTheDelegateTogether() throws Exception {
        Probe probe = new Probe();
        Codec<Integer> codec = new SynchronizedCodec<>(probe);
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> all = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int value = i;
            Thread t = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    return;
                }
                for (int k = 0; k < 5; k++) {
                    codec.encodeStart(JsonOps.INSTANCE, value);
                    codec.parse(JsonOps.INSTANCE, new JsonPrimitive(value));
                }
            });
            all.add(t);
            t.start();
        }
        start.countDown();
        for (Thread t : all) {
            t.join();
        }
        assertEquals(1, probe.most.get());
        assertTrue(probe.inside.get() == 0);
    }

    @Test
    void releasesTheLockWhenTheDelegateThrows() {
        Codec<Integer> boom = new Codec<>() {
            @Override
            public <T> DataResult<Pair<Integer, T>> decode(DynamicOps<T> ops, T input) {
                throw new IllegalStateException("boom");
            }

            @Override
            public <T> DataResult<T> encode(Integer input, DynamicOps<T> ops, T prefix) {
                return DataResult.success(prefix);
            }
        };
        Codec<Integer> codec = new SynchronizedCodec<>(boom);
        try {
            codec.decode(JsonOps.INSTANCE, new JsonPrimitive(1));
        } catch (IllegalStateException expected) {
            // the lock must be free again
        }
        // Another thread would block forever if the lock had stayed taken.
        Thread other = new Thread(() -> codec.encode(1, JsonOps.INSTANCE, new JsonPrimitive(0)));
        other.start();
        try {
            other.join(2000);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        assertTrue(!other.isAlive());
    }
}
