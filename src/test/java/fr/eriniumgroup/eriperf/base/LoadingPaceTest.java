package fr.eriniumgroup.eriperf.base;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoadingPaceTest {
    private static final long MILLI = 1_000_000L;

    private final AtomicLong clock = new AtomicLong();

    private LoadingPace pace(int chunksPerSecond) {
        LoadingPace pace = new LoadingPace(this.clock::get);
        pace.set(chunksPerSecond);
        return pace;
    }

    /** As many chunks as the pace allows right now. */
    private static int takeAll(LoadingPace pace) {
        int taken = 0;
        while (taken < 1000 && pace.ready()) {
            pace.take();
            taken++;
        }
        return taken;
    }

    @Test
    void zeroNeverHoldsAChunkBack() {
        assertEquals(1000, takeAll(pace(0)));
    }

    @Test
    void aTenthOfASecondMayBeAskedForAtOnceThenTheRestFollowsTheClock() {
        LoadingPace pace = pace(100);

        assertEquals(10, takeAll(pace));
        this.clock.addAndGet(50 * MILLI);
        assertEquals(5, takeAll(pace));
    }

    @Test
    void anIdleTimeIsNotSavedUp() {
        LoadingPace pace = pace(100);
        takeAll(pace);

        this.clock.addAndGet(10_000 * MILLI);

        assertEquals(10, takeAll(pace));
    }

    @Test
    void aVerySlowPaceStillLoads() {
        LoadingPace pace = pace(1);

        assertEquals(1, takeAll(pace));
        this.clock.addAndGet(1_000 * MILLI);
        assertEquals(1, takeAll(pace));
    }

    @Test
    void aChangeAppliesAtOnce() {
        LoadingPace pace = pace(1);
        takeAll(pace);

        pace.set(0);

        assertEquals(1000, takeAll(pace));
        assertEquals(0, pace.chunksPerSecond());
    }

    @Test
    void heldTasksRunInOrderAsThePaceAllows() {
        LoadingPace pace = pace(20);
        List<Integer> run = new ArrayList<>();
        PacedTasks tasks = new PacedTasks(Runnable::run, pace);

        for (int i = 0; i < 5; i++) {
            int number = i;
            tasks.accept(() -> run.add(number));
        }
        assertEquals(List.of(0, 1), run);

        this.clock.addAndGet(100 * MILLI);
        tasks.drain();
        assertEquals(List.of(0, 1, 2, 3), run);

        pace.set(0);
        tasks.drain();
        assertEquals(List.of(0, 1, 2, 3, 4), run);
    }

    @Test
    void anUnlimitedPaceRunsEveryTaskAsItComes() {
        List<Integer> run = new ArrayList<>();
        PacedTasks tasks = new PacedTasks(Runnable::run, pace(0));

        tasks.accept(() -> run.add(1));
        tasks.accept(() -> run.add(2));

        assertEquals(List.of(1, 2), run);
    }
}
