package fr.eriniumgroup.eriperf.base;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;

/** Hands tasks over as they come, holding back those the pace does not allow yet; their order is kept. */
public final class PacedTasks implements Consumer<Runnable> {
    private final Consumer<Runnable> target;
    private final LoadingPace pace;
    private final Queue<Runnable> waiting = new ArrayDeque<>();

    public PacedTasks(Consumer<Runnable> target, LoadingPace pace) {
        this.target = target;
        this.pace = pace;
    }

    @Override
    public void accept(Runnable task) {
        synchronized (this.waiting) {
            this.waiting.add(task);
        }
        drain();
    }

    /** To be called now and then, for the tasks still held. */
    public void drain() {
        while (true) {
            Runnable task;
            synchronized (this.waiting) {
                if (this.waiting.isEmpty() || !this.pace.ready()) {
                    return;
                }
                this.pace.take();
                task = this.waiting.poll();
            }
            this.target.accept(task);
        }
    }
}
