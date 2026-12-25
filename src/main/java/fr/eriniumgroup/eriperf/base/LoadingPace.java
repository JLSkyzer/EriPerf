package fr.eriniumgroup.eriperf.base;

import java.util.function.LongSupplier;

/**
 * How many chunks a second the surroundings of the players are asked for. The faster terrain arrives, the more the
 * machine builds and draws at once: the player chooses between terrain sooner and steadier frames. The world is the
 * same at any pace.
 */
public final class LoadingPace {
    private static final double NANOS_PER_SECOND = 1e9;
    /** What may be asked for at once after a pause, as a share of a second: two server ticks. */
    private static final double BURST_SECONDS = 0.1;

    private final LongSupplier nanos;
    private volatile int chunksPerSecond;
    private double available;
    private long refilledAt;

    public LoadingPace(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** The pace of the running game, from the settings until the command changes it. */
    public static LoadingPace players() {
        return Holder.PLAYERS;
    }

    /** @param chunksPerSecond 0 for as fast as the machine can */
    public synchronized void set(int chunksPerSecond) {
        this.chunksPerSecond = chunksPerSecond;
        this.available = burst(chunksPerSecond);
        this.refilledAt = this.nanos.getAsLong();
    }

    public int chunksPerSecond() {
        return this.chunksPerSecond;
    }

    /** Whether another chunk may be asked for now. */
    public synchronized boolean ready() {
        if (this.chunksPerSecond == 0) {
            return true;
        }
        long now = this.nanos.getAsLong();
        double earned = (now - this.refilledAt) / NANOS_PER_SECOND * this.chunksPerSecond;
        this.available = Math.min(burst(this.chunksPerSecond), this.available + earned);
        this.refilledAt = now;
        return this.available >= 1;
    }

    /** Counts a chunk that {@link #ready()} allowed. */
    public synchronized void take() {
        if (this.chunksPerSecond != 0) {
            this.available--;
        }
    }

    private static double burst(int chunksPerSecond) {
        return Math.max(1, chunksPerSecond * BURST_SECONDS);
    }

    private static final class Holder {
        private static final LoadingPace PLAYERS = new LoadingPace(System::nanoTime);

        static {
            PLAYERS.set(Settings.get().chunksPerSecond());
        }
    }
}
