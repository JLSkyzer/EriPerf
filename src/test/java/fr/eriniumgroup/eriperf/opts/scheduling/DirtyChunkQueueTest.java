package fr.eriniumgroup.eriperf.opts.scheduling;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DirtyChunkQueueTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final DirtyChunkQueue queue = new DirtyChunkQueue(20_000, now::get);

    @Test
    void aChunkIsDueOnceLeftAloneForTheDelay() {
        queue.changed(7);
        now.addAndGet(19_999);
        assertEquals(DirtyChunkQueue.NONE, queue.pollDue());

        now.addAndGet(1);
        assertEquals(7, queue.pollDue());
        assertEquals(DirtyChunkQueue.NONE, queue.pollDue());
    }

    @Test
    void aChunkThatNeverStopsChangingIsStillDueAfterThreeDelays() {
        for (int i = 0; i < 6; i++) {
            queue.changed(9);
            assertEquals(DirtyChunkQueue.NONE, queue.pollDue());
            now.addAndGet(10_000);
        }
        queue.changed(9);

        assertEquals(9, queue.pollDue());
        now.addAndGet(20_000);
        assertEquals(DirtyChunkQueue.NONE, queue.pollDue());
    }

    @Test
    void changingAChunkAgainStartsItsWaitOverAndPutsItBehind() {
        queue.changed(1);
        now.addAndGet(5);
        queue.changed(2);
        now.addAndGet(5);
        queue.changed(1);

        now.addAndGet(19_995);
        assertEquals(2, queue.pollDue());
        assertEquals(DirtyChunkQueue.NONE, queue.pollDue());

        now.addAndGet(5);
        assertEquals(1, queue.pollDue());
    }
}
