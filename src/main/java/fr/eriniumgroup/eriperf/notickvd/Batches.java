package fr.eriniumgroup.eriperf.notickvd;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/**
 * Actions queued by one thread and run by another, a whole batch at a time: a player who changes chunk leaves one and
 * enters another, and seen halfway that would let go of every chunk around them.
 */
final class Batches {
    private final Queue<Runnable> queued = new ConcurrentLinkedQueue<>();
    private final Queue<List<Runnable>> published = new ConcurrentLinkedQueue<>();

    void add(Runnable action) {
        this.queued.add(action);
    }

    /** For the adding thread only, between two of its own operations. */
    void publish() {
        List<Runnable> batch = new ArrayList<>();
        for (Runnable action; (action = this.queued.poll()) != null; ) {
            batch.add(action);
        }
        if (!batch.isEmpty()) {
            this.published.add(batch);
        }
    }

    boolean hasPublished() {
        return !this.published.isEmpty();
    }

    void runPublished(Consumer<Runnable> runner) {
        for (List<Runnable> batch; (batch = this.published.poll()) != null; ) {
            batch.forEach(runner);
        }
    }
}
