package fr.eriniumgroup.eriperf.base.counters;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The counters as text, for the command and for the log. */
public final class Report {
    private static final int RUNNING_SHOWN = 20;

    private Report() {
    }

    public static List<String> lines(ChunkCounters counters, long nowNanos) {
        List<String> lines = new ArrayList<>();
        lines.add(format("Chunks: generated %d (%.1f/s), from disk %d (%.1f/s), over the last 10 s",
                counters.generated(), counters.generatedPerSecond(nowNanos), counters.fromDisk(),
                counters.fromDiskPerSecond(nowNanos)));
        lines.add(format("Chunk writes: saved %d, rewritten %d (full chunks read from disk before)", counters.saved(),
                counters.rewritten()));
        lines.add(format("Generation steps: running %d, finished %d", counters.inFlight(), counters.finishedSteps()));
        lines.add(format("Server tick: mean %.1f ms, max %.1f ms (last 200)", counters.meanTickMillis(),
                counters.maxTickMillis()));
        lines.add("Steps: count, then time from start to end, waiting included");
        counters.steps().forEach((status, stats) -> lines.add(format("  %s: %d, mean %.2f ms, max %.2f ms", status,
                stats.count(), stats.totalNanos() / 1e6 / Math.max(1, stats.count()), stats.maxNanos() / 1e6)));
        return lines;
    }

    /** The steps still running, oldest first, then the last events. */
    public static List<String> trouble(ChunkCounters counters, EventRing events, long nowNanos) {
        List<String> lines = new ArrayList<>();
        var running = counters.running();
        lines.add(format("Steps still running: %d", running.size()));
        running.stream().limit(RUNNING_SHOWN).forEach(step -> lines.add(format("  %s %s [%d, %d] for %.1f s on %s",
                step.status, step.dimension, step.x, step.z, (nowNanos - step.startNanos) / 1e9, step.thread)));
        lines.add("Last events:");
        events.snapshot().forEach(event -> lines.add("  " + event));
        return lines;
    }

    private static String format(String pattern, Object... values) {
        return String.format(Locale.ROOT, pattern, values);
    }
}
