package fr.eriniumgroup.eriperf.threading.worldgen;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchedulingTest {
    /** The scheduler's single thread, run by hand. */
    private final Queue<Runnable> tasks = new ArrayDeque<>();
    private final Executor thread = tasks::add;
    private final List<String> started = new ArrayList<>();
    private final List<CompletableFuture<Void>> running = new ArrayList<>();

    private void drain() {
        Runnable task;
        while ((task = tasks.poll()) != null) {
            task.run();
        }
    }

    private SchedulingManager manager(int maxRunning) {
        return new SchedulingManager(thread, Runnable::run, maxRunning, 46);
    }

    private CompletableFuture<Void> submit(SchedulingManager manager, String name, boolean async, long... locks) {
        return new NeighborLockingTask<Void>(manager, locks[0], locks, () -> {
            started.add(name);
            CompletableFuture<Void> work = new CompletableFuture<>();
            running.add(work);
            return work;
        }, async).getFuture();
    }

    private void finish(int index) {
        running.get(index).complete(null);
        drain();
    }

    @Test
    void stepsSharingAChunkDoNotRunTogetherAndOthersOvertake() {
        SchedulingManager manager = manager(8);
        submit(manager, "a", false, 1, 2);
        submit(manager, "b", false, 2, 3);
        submit(manager, "c", false, 4);
        drain();
        assertEquals(List.of("a", "c"), started);
        finish(0);
        assertEquals(List.of("a", "c", "b"), started);
    }

    @Test
    void noMoreThanTheLimitRunAtOnceAndAsyncStepsNeitherTakeNorGiveASlot() {
        SchedulingManager manager = manager(1);
        submit(manager, "light", true, 10);
        submit(manager, "a", false, 1);
        submit(manager, "b", false, 2);
        drain();
        assertEquals(List.of("light", "a"), started);
        // Finishing the async step must not free a slot it never held.
        finish(0);
        assertEquals(List.of("light", "a"), started);
        finish(1);
        assertEquals(List.of("light", "a", "b"), started);
    }

    @Test
    void theClosestLevelRunsFirst() {
        SchedulingManager manager = manager(1);
        submit(manager, "first", false, 1);
        drain();
        manager.updatePriorityFromLevel(3, 20);
        submit(manager, "far", false, 2);
        submit(manager, "near", false, 3);
        drain();
        finish(0);
        assertEquals(List.of("first", "near"), started);
    }

    @Test
    void theChunkTheServerWaitsForRunsFirst() {
        SchedulingManager manager = manager(1);
        long near = ChunkPos.asLong(100, 100);
        submit(manager, "first", false, 1);
        drain();
        manager.updatePriorityFromLevel(2, 20);
        submit(manager, "ticketed", false, 2);
        submit(manager, "awaited", false, near);
        manager.setCurrentSyncLoad(new ChunkPos(100, 100));
        drain();
        finish(0);
        assertEquals(List.of("first", "awaited"), started);
    }

    @Test
    void aStepThatFailsToStartReleasesItsChunksAndItsSlot() {
        SchedulingManager manager = manager(1);
        IllegalStateException broken = new IllegalStateException("boom");
        CompletableFuture<Void> failed = new NeighborLockingTask<Void>(manager, 1, new long[]{1}, () -> {
            throw broken;
        }, false).getFuture();
        submit(manager, "next", false, 1);
        drain();
        assertTrue(failed.isCompletedExceptionally());
        assertEquals(List.of("next"), started);
    }

    @Test
    void theStepWaitingForAChunkGetsItBeforeTheOnesQueuedBehind() {
        SchedulingManager manager = manager(2);
        manager.updatePriorityFromLevel(2, 10);
        submit(manager, "a", false, 1);
        submit(manager, "near", false, 2, 1);
        submit(manager, "other", false, 9);
        submit(manager, "far", false, 3, 1);
        drain();
        assertEquals(List.of("a", "other"), started);
        finish(0);
        assertEquals(List.of("a", "other", "near"), started);
    }

    @Test
    void theFutureGivesTheResultOfTheStep() {
        SchedulingManager manager = manager(2);
        CompletableFuture<Void> done = submit(manager, "a", false, 1);
        drain();
        assertFalse(done.isDone());
        finish(0);
        assertTrue(done.isDone());
    }

    @Test
    void theQueueServesTheLowestPriorityNumberEvenWhenItArrivesLate() {
        DynamicPriorityQueue<String> queue = new DynamicPriorityQueue<>(4);
        queue.enqueue("c", 3);
        assertEquals("c", queue.dequeue());
        assertNull(queue.dequeue());
        queue.enqueue("b", 2);
        queue.enqueue("a", 3);
        queue.changePriority("a", 0);
        assertEquals("a", queue.dequeue());
        assertEquals("b", queue.dequeue());
        assertNull(queue.dequeue());
    }

    @Test
    void oneAtATimeQueueWaitsForThePreviousStepEvenWhenItFails() {
        SerialQueue queue = new SerialQueue();
        CompletableFuture<String> first = new CompletableFuture<>();
        List<String> ran = new ArrayList<>();
        CompletableFuture<String> a = queue.run(() -> {
            ran.add("a");
            return first;
        }, Runnable::run);
        CompletableFuture<String> b = queue.run(() -> {
            ran.add("b");
            return CompletableFuture.completedFuture("b");
        }, Runnable::run);
        assertEquals(List.of("a"), ran);
        first.completeExceptionally(new IllegalStateException());
        assertEquals(List.of("a", "b"), ran);
        assertTrue(a.isCompletedExceptionally());
        assertEquals("b", b.join());
    }
}
