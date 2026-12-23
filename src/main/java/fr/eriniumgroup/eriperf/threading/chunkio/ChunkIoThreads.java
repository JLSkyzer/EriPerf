/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.chunkio;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/** The threads of the game's writers that keep one of their own instead of sharing the game's IO pool. */
public final class ChunkIoThreads {
    private static final AtomicLong SERIAL = new AtomicLong();

    private ChunkIoThreads() {
    }

    public static ExecutorService create() {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "EriPerf chunk io #" + SERIAL.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
    }
}
