package fr.eriniumgroup.eriperf.base;

import fr.eriniumgroup.eriperf.base.counters.StallDetector;

import java.util.function.BooleanSupplier;

/** Writes the last events to the log when steps are running and none finishes. */
public final class Watchdog {
    private final Thread thread;

    private Watchdog(int stallSeconds, BooleanSupplier paused) {
        StallDetector detector = new StallDetector(stallSeconds * 1_000_000_000L);
        thread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                if (detector.check(System.nanoTime(), Monitor.COUNTERS.inFlight(), Monitor.COUNTERS.finishedSteps(),
                        paused.getAsBoolean())) {
                    Monitor.dump("no generation step has finished for " + stallSeconds + " s", null);
                }
            }
        }, "EriPerf watchdog");
        thread.setDaemon(true);
    }

    public static Watchdog start(int stallSeconds, BooleanSupplier paused) {
        Watchdog watchdog = new Watchdog(stallSeconds, paused);
        watchdog.thread.start();
        return watchdog;
    }

    public void stop() {
        thread.interrupt();
    }
}
