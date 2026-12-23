/*
 * Ported from C2ME (c2me-base, GlobalExecutors and C2MENormalWorkerThreadFactory), Copyright (c) 2021-2024 ishland and
 * contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.base;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The mod's worker threads, as many as {@link ThreadCount} says, created the first time something needs them. They
 * run the work that does not touch game state: compressing and decompressing chunk data for now.
 */
public final class WorkerPool {
    private static final ThreadGroup GROUP = new ThreadGroup("eriperf");

    private WorkerPool() {
    }

    /** The shared pool, with the thread count of {@link Settings}. */
    public static ExecutorService get() {
        return Holder.POOL;
    }

    public static ExecutorService create(int threads) {
        return create(threads, "worker");
    }

    public static ExecutorService create(int threads, String role) {
        AtomicLong serial = new AtomicLong();
        ThreadFactory factory = task -> {
            Thread thread = new Thread(GROUP, task, "EriPerf " + role + " #" + serial.incrementAndGet());
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        };
        return Executors.newFixedThreadPool(threads, factory);
    }

    /** True for a thread of any pool made by this class. */
    public static boolean isWorker(Thread thread) {
        return thread.getThreadGroup() == GROUP;
    }

    private static final class Holder {
        static final ExecutorService POOL = create(Settings.get().threads().threads());
    }
}
