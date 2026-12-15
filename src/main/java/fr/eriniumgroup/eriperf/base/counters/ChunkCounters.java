package fr.eriniumgroup.eriperf.base.counters;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** What the chunk system is doing, cheap enough to stay on. Safe to call from any thread. */
public final class ChunkCounters {
    private static final long SECOND = 1_000_000_000L;
    private static final int RATE_SECONDS = 10;
    private static final int TICKS_KEPT = 200;

    /** One generation step that has started. Identity matters: two equal steps are two steps. */
    public static final class Step {
        public final String status;
        public final String dimension;
        public final int x;
        public final int z;
        public final String thread;
        public final long startNanos;

        private Step(String status, String dimension, int x, int z, long startNanos) {
            this.status = status;
            this.dimension = dimension;
            this.x = x;
            this.z = z;
            this.thread = Thread.currentThread().getName();
            this.startNanos = startNanos;
        }
    }

    public record StepStats(long count, long totalNanos, long maxNanos) {
    }

    private static final class Timing {
        final LongAdder count = new LongAdder();
        final LongAdder total = new LongAdder();
        final AtomicLong max = new AtomicLong();
    }

    /** Chunks per second over the last complete seconds. */
    private static final class Rate {
        private final long[] second = new long[RATE_SECONDS + 1];
        private final long[] count = new long[RATE_SECONDS + 1];

        synchronized void clear() {
            Arrays.fill(count, 0);
        }

        synchronized void add(long nowNanos) {
            long now = Math.floorDiv(nowNanos, SECOND);
            int slot = (int) Math.floorMod(now, (long) second.length);
            if (second[slot] != now) {
                second[slot] = now;
                count[slot] = 0;
            }
            count[slot]++;
        }

        synchronized double perSecond(long nowNanos) {
            long now = Math.floorDiv(nowNanos, SECOND);
            long total = 0;
            for (int slot = 0; slot < second.length; slot++) {
                if (second[slot] >= now - RATE_SECONDS && second[slot] < now) {
                    total += count[slot];
                }
            }
            return total / (double) RATE_SECONDS;
        }
    }

    private final LongAdder generated = new LongAdder();
    private final LongAdder fromDisk = new LongAdder();
    private final LongAdder saved = new LongAdder();
    private final LongAdder rewritten = new LongAdder();
    private final LongAdder finishedSteps = new LongAdder();
    private final Rate generatedRate = new Rate();
    private final Rate fromDiskRate = new Rate();
    private final Map<String, Timing> timings = new ConcurrentHashMap<>();
    private final Map<Step, Boolean> running = new ConcurrentHashMap<>();
    private final long[] ticks = new long[TICKS_KEPT];
    private int tickCount;

    /** Forgets everything, the steps still running included: a new world starts. */
    public void clear() {
        generated.reset();
        fromDisk.reset();
        saved.reset();
        rewritten.reset();
        finishedSteps.reset();
        generatedRate.clear();
        fromDiskRate.clear();
        timings.clear();
        running.clear();
        synchronized (this) {
            Arrays.fill(ticks, 0);
            tickCount = 0;
        }
    }

    public void loaded(boolean isGenerated, long nowNanos) {
        (isGenerated ? generated : fromDisk).increment();
        (isGenerated ? generatedRate : fromDiskRate).add(nowNanos);
    }

    /**
     * @param cameFromDisk the chunk was read from disk before being written again
     */
    public void saved(boolean cameFromDisk) {
        saved.increment();
        if (cameFromDisk) {
            rewritten.increment();
        }
    }

    public synchronized void tick(long durationNanos) {
        ticks[tickCount % TICKS_KEPT] = durationNanos;
        tickCount++;
    }

    public Step stepStarted(String status, String dimension, int x, int z, long nowNanos) {
        Step step = new Step(status, dimension, x, z, nowNanos);
        running.put(step, Boolean.TRUE);
        return step;
    }

    /**
     * Runs a step's work and calls {@code done} once it is over: when the call throws, with what it threw, or when the
     * future it returns completes, with its failure or {@code null}. Nothing of the work is changed: the same future is
     * returned, the same error goes on.
     */
    public static <T> CompletableFuture<T> follow(Supplier<CompletableFuture<T>> work, Consumer<Throwable> done) {
        CompletableFuture<T> future;
        try {
            future = work.get();
        } catch (Throwable error) {
            done.accept(error);
            throw error;
        }
        future.whenComplete((result, error) -> done.accept(error));
        return future;
    }

    public void stepFinished(Step step, long nowNanos) {
        if (running.remove(step) == null) {
            return;
        }
        long nanos = nowNanos - step.startNanos;
        Timing timing = timings.computeIfAbsent(step.status, status -> new Timing());
        timing.count.increment();
        timing.total.add(nanos);
        timing.max.accumulateAndGet(nanos, Math::max);
        finishedSteps.increment();
    }

    public long generated() {
        return generated.sum();
    }

    public long fromDisk() {
        return fromDisk.sum();
    }

    public long saved() {
        return saved.sum();
    }

    public long rewritten() {
        return rewritten.sum();
    }

    public long finishedSteps() {
        return finishedSteps.sum();
    }

    public int inFlight() {
        return running.size();
    }

    public double generatedPerSecond(long nowNanos) {
        return generatedRate.perSecond(nowNanos);
    }

    public double fromDiskPerSecond(long nowNanos) {
        return fromDiskRate.perSecond(nowNanos);
    }

    public synchronized double meanTickMillis() {
        int kept = Math.min(tickCount, TICKS_KEPT);
        long total = 0;
        for (int i = 0; i < kept; i++) {
            total += ticks[i];
        }
        return kept == 0 ? 0 : total / (double) kept / 1e6;
    }

    public synchronized double maxTickMillis() {
        long max = 0;
        for (int i = 0; i < Math.min(tickCount, TICKS_KEPT); i++) {
            max = Math.max(max, ticks[i]);
        }
        return max / 1e6;
    }

    public Collection<Step> running() {
        List<Step> steps = new ArrayList<>(running.keySet());
        steps.sort((a, b) -> Long.compare(a.startNanos, b.startNanos));
        return steps;
    }

    public Map<String, StepStats> steps() {
        Map<String, StepStats> stats = new TreeMap<>();
        timings.forEach((status, timing) -> stats.put(status,
                new StepStats(timing.count.sum(), timing.total.sum(), timing.max.get())));
        return stats;
    }
}
