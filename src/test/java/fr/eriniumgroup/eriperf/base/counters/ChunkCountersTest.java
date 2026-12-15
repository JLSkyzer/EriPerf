package fr.eriniumgroup.eriperf.base.counters;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChunkCountersTest {
    private static final long SECOND = 1_000_000_000L;

    private final ChunkCounters counters = new ChunkCounters();

    @Test
    void loadedChunksAreSplitByOriginAndRatedOverTheLastTenSeconds() {
        for (int i = 0; i < 30; i++) {
            counters.loaded(true, 100 * SECOND + i);
        }
        counters.loaded(false, 105 * SECOND);

        assertEquals(30, counters.generated());
        assertEquals(1, counters.fromDisk());
        // La seconde en cours n'est pas finie : elle ne compte pas encore.
        assertEquals(0.0, counters.generatedPerSecond(100 * SECOND + 500));
        assertEquals(3.0, counters.generatedPerSecond(101 * SECOND));
        assertEquals(0.1, counters.fromDiskPerSecond(106 * SECOND));
        assertEquals(0.0, counters.generatedPerSecond(200 * SECOND));
    }

    @Test
    void stepsAreTimedPerStatusAndListedWhileTheyRun() {
        ChunkCounters.Step noise = counters.stepStarted("noise", "minecraft:overworld", 3, -4, 10);
        ChunkCounters.Step surface = counters.stepStarted("surface", "minecraft:overworld", 3, -4, 12);

        assertEquals(2, counters.inFlight());
        assertEquals("noise", counters.running().stream().filter(step -> step == noise).findFirst().orElseThrow()
                .status);
        assertEquals(Thread.currentThread().getName(), noise.thread);

        counters.stepFinished(noise, 40);
        counters.stepFinished(noise, 90);
        counters.stepFinished(counters.stepStarted("noise", "minecraft:overworld", 0, 0, 0), 10);

        assertEquals(1, counters.inFlight());
        assertEquals(2, counters.finishedSteps());
        ChunkCounters.StepStats stats = counters.steps().get("noise");
        assertEquals(2, stats.count());
        assertEquals(40, stats.totalNanos());
        assertEquals(30, stats.maxNanos());
        counters.stepFinished(surface, 20);
        assertEquals(0, counters.inFlight());
    }

    @Test
    void onlyChunksThatCameFromDiskCountAsRewritten() {
        counters.saved(false);
        counters.saved(true);
        counters.saved(true);

        assertEquals(3, counters.saved());
        assertEquals(2, counters.rewritten());
    }

    @Test
    void tickTimeKeepsOnlyTheLastTwoHundredTicks() {
        counters.tick(1_000_000_000L);
        for (int i = 0; i < 200; i++) {
            counters.tick(10_000_000L);
        }
        counters.tick(30_000_000L);

        assertEquals(10.1, counters.meanTickMillis(), 1e-9);
        assertEquals(30.0, counters.maxTickMillis(), 1e-9);
    }

    @Test
    void manyThreadsLoseNothing() {
        IntStream.range(0, 20_000).parallel().forEach(i -> {
            counters.loaded(i % 2 == 0, 5 * SECOND);
            counters.stepFinished(counters.stepStarted("noise", "d", i, 0, 0), 7);
        });

        assertEquals(10_000, counters.generated());
        assertEquals(10_000, counters.fromDisk());
        assertEquals(0, counters.inFlight());
        assertEquals(20_000, counters.steps().get("noise").count());
        assertEquals(1000.0, counters.generatedPerSecond(6 * SECOND));
    }

    @Test
    void clearingForgetsTheLastWorldAndItsUnfinishedSteps() {
        counters.loaded(true, SECOND);
        counters.loaded(false, SECOND);
        counters.saved(true);
        counters.tick(5_000_000);
        counters.stepFinished(counters.stepStarted("noise", "d", 0, 0, 0), 7);
        ChunkCounters.Step left = counters.stepStarted("light", "d", 0, 0, 0);

        counters.clear();
        counters.stepFinished(left, 9);

        assertEquals(0, counters.generated() + counters.fromDisk() + counters.saved() + counters.rewritten());
        assertEquals(0, counters.inFlight());
        assertEquals(0, counters.finishedSteps());
        assertEquals(0, counters.steps().size());
        assertEquals(0.0, counters.generatedPerSecond(2 * SECOND));
        assertEquals(0.0, counters.maxTickMillis());
    }

    @Test
    void anOldestStepStartedIsListedFirst() {
        counters.stepStarted("b", "d", 0, 0, 20);
        counters.stepStarted("a", "d", 0, 0, 10);

        assertEquals("a", counters.running().iterator().next().status);
    }

    @Test
    void workThatThrowsIsDoneAtOnceAndTheSameErrorGoesOn() {
        List<Throwable> done = new ArrayList<>();
        IllegalStateException boom = new IllegalStateException("boom");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> ChunkCounters.follow(() -> {
                    throw boom;
                }, done::add));

        assertSame(boom, thrown);
        assertEquals(List.of(boom), done);
    }

    @Test
    void workIsDoneWhenItsFutureCompletesAndThatFutureIsTheOneReturned() {
        List<Throwable> done = new ArrayList<>();
        CompletableFuture<String> work = new CompletableFuture<>();

        assertSame(work, ChunkCounters.follow(() -> work, done::add));
        assertEquals(0, done.size());
        work.complete("chunk");

        assertEquals(1, done.size());
        assertNull(done.get(0));
    }
}
