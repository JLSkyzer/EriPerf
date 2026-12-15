package fr.eriniumgroup.eriperf.base;

import fr.eriniumgroup.eriperf.EriPerf;
import fr.eriniumgroup.eriperf.base.counters.ChunkCounters;
import fr.eriniumgroup.eriperf.base.counters.EventRing;
import fr.eriniumgroup.eriperf.base.counters.Report;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** The live counters of the running game. */
public final class Monitor {
    /** At most one dump per failing step in this delay: a broken world generator fails on every chunk. */
    private static final long BETWEEN_DUMPS_NANOS = 30_000_000_000L;

    public static final ChunkCounters COUNTERS = new ChunkCounters();
    public static final EventRing EVENTS = new EventRing(Settings.get().eventBuffer());

    private static long lastDump = System.nanoTime() - BETWEEN_DUMPS_NANOS;

    private Monitor() {
    }

    /** Counts and times one generation step around the game's own work. */
    public static <T> CompletableFuture<T> step(String status, String dimension, int x, int z,
            Supplier<CompletableFuture<T>> work) {
        EVENTS.add("start " + status, dimension, x, z);
        ChunkCounters.Step step = COUNTERS.stepStarted(status, dimension, x, z, System.nanoTime());
        return ChunkCounters.follow(work, error -> stepFinished(step, error));
    }

    private static void stepFinished(ChunkCounters.Step step, Throwable error) {
        long now = System.nanoTime();
        COUNTERS.stepFinished(step, now);
        EVENTS.add((error == null ? "done " : "failed ") + step.status, step.dimension, step.x, step.z);
        if (Settings.get().debug(ModModule.BASE)) {
            EriPerf.LOGGER.info("EriPerf: {} {} [{}, {}] in {} ms on {}", step.status, step.dimension, step.x, step.z,
                    (now - step.startNanos) / 1_000_000, step.thread);
        }
        if (error != null && mayDump(now)) {
            dump("step " + step.status + " failed at " + step.dimension + " [" + step.x + ", " + step.z + "]", error);
        }
    }

    private static synchronized boolean mayDump(long now) {
        if (now - lastDump < BETWEEN_DUMPS_NANOS) {
            return false;
        }
        lastDump = now;
        return true;
    }

    public static void dump(String why, Throwable error) {
        EriPerf.LOGGER.warn("EriPerf: {}\n{}", why,
                String.join("\n", Report.trouble(COUNTERS, EVENTS, System.nanoTime())), error);
    }
}
