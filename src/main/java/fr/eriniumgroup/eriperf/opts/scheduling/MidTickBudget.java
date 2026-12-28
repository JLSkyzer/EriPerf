package fr.eriniumgroup.eriperf.opts.scheduling;

/**
 * How long the chunk tasks run in the middle of one server tick have taken. A new one starts only under the limit, so
 * that a tick is lengthened by that much and by the last task, however many are waiting.
 */
public final class MidTickBudget {
    private final long limit;
    private int tick;
    private long spent;

    public MidTickBudget(long limit) {
        this.limit = limit;
    }

    /** Whether a task may start during this tick. */
    public boolean allows(int tick) {
        if (tick != this.tick) {
            this.tick = tick;
            this.spent = 0;
        }
        return this.spent < this.limit;
    }

    public void spent(long nanos) {
        this.spent += nanos;
    }
}
