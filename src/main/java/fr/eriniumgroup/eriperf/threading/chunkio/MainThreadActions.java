/*
 * Ported from C2ME (c2me-threading-chunkio, ChunkIoMainThreadTaskUtils), Copyright (c) 2021-2024 ishland and
 * contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.chunkio;

import java.util.List;
import java.util.function.Supplier;

/**
 * What a chunk being read off the server thread must still do on it: its points of interest, the capabilities mods
 * attach and read, the load event. The reader queues them in the order it meets them; the server thread runs them
 * before anything else can see the chunk.
 *
 * <p>Unlike C2ME's, a failing action is not swallowed: a chunk whose capabilities could not be read is a failed load.
 */
public final class MainThreadActions {
    private static final ThreadLocal<List<Runnable>> COLLECTING = new ThreadLocal<>();

    private MainThreadActions() {
    }

    /** Runs {@code supplier}, queuing into {@code deferred} what it passes to {@link #runOrDefer} on this thread. */
    public static <T> T collect(List<Runnable> deferred, Supplier<T> supplier) {
        List<Runnable> previous = COLLECTING.get();
        COLLECTING.set(deferred);
        try {
            return supplier.get();
        } finally {
            if (previous == null) {
                COLLECTING.remove();
            } else {
                COLLECTING.set(previous);
            }
        }
    }

    /** True while this thread is inside {@link #collect}. */
    public static boolean collecting() {
        return COLLECTING.get() != null;
    }

    public static void runOrDefer(Runnable action) {
        List<Runnable> deferred = COLLECTING.get();
        if (deferred == null) {
            action.run();
        } else {
            deferred.add(action);
        }
    }

    public static void run(List<Runnable> deferred) {
        for (Runnable action : deferred) {
            action.run();
        }
    }
}
