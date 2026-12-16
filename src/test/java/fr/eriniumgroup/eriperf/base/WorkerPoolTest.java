package fr.eriniumgroup.eriperf.base;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkerPoolTest {
    @Test
    void itsThreadsAreNamedDaemonAndOneStepBelowNormalPriority() throws Exception {
        ExecutorService pool = WorkerPool.create(2);
        try {
            Thread thread = pool.submit(Thread::currentThread).get(5, TimeUnit.SECONDS);

            assertTrue(thread.getName().startsWith("EriPerf worker #"), thread.getName());
            assertTrue(thread.isDaemon());
            assertEquals(Thread.NORM_PRIORITY - 1, thread.getPriority());
            assertTrue(WorkerPool.isWorker(thread));
            assertTrue(!WorkerPool.isWorker(Thread.currentThread()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void itNeverRunsMoreTasksAtOnceThanItHasThreads() throws Exception {
        ExecutorService pool = WorkerPool.create(2);
        try {
            java.util.concurrent.atomic.AtomicInteger running = new java.util.concurrent.atomic.AtomicInteger();
            java.util.concurrent.atomic.AtomicInteger peak = new java.util.concurrent.atomic.AtomicInteger();
            java.util.List<java.util.concurrent.Future<?>> done = new java.util.ArrayList<>();
            for (int i = 0; i < 20; i++) {
                done.add(pool.submit(() -> {
                    peak.accumulateAndGet(running.incrementAndGet(), Math::max);
                    try {
                        Thread.sleep(5);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    running.decrementAndGet();
                }));
            }
            for (java.util.concurrent.Future<?> future : done) {
                future.get(5, TimeUnit.SECONDS);
            }

            assertEquals(2, peak.get());
        } finally {
            pool.shutdownNow();
        }
    }
}
