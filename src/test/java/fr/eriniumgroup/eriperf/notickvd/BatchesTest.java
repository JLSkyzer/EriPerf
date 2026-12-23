package fr.eriniumgroup.eriperf.notickvd;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatchesTest {
    private final Batches batches = new Batches();
    private final List<String> ran = new ArrayList<>();

    private void add(String name) {
        this.batches.add(() -> this.ran.add(name));
    }

    /** A player changing chunk leaves one and enters another: the worker must never see the first half alone. */
    @Test
    void whatIsNotYetPublishedWaitsForTheWholeBatch() {
        add("first");
        this.batches.publish();
        add("leave");
        this.batches.runPublished(Runnable::run);
        assertEquals(List.of("first"), this.ran);

        add("enter");
        this.batches.publish();
        this.batches.runPublished(Runnable::run);
        assertEquals(List.of("first", "leave", "enter"), this.ran);
    }

    @Test
    void publishedBatchesKeepTheirOrderUntilTheyAreRun() {
        add("a");
        this.batches.publish();
        add("b");
        this.batches.publish();
        assertTrue(this.batches.hasPublished());
        this.batches.runPublished(Runnable::run);
        assertEquals(List.of("a", "b"), this.ran);
        assertFalse(this.batches.hasPublished());
    }

    @Test
    void publishingNothingLeavesNothingToRun() {
        this.batches.publish();
        assertFalse(this.batches.hasPublished());
    }
}
