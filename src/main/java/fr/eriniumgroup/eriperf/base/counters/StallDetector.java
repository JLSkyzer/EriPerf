package fr.eriniumgroup.eriperf.base.counters;

/** Says, once per episode, that steps are running and none has finished for too long. Not thread safe. */
public final class StallDetector {
    private final long timeoutNanos;
    private long finished = -1;
    private long since;
    private boolean reported;

    public StallDetector(long timeoutNanos) {
        this.timeoutNanos = timeoutNanos;
    }

    public boolean check(long nowNanos, int inFlight, long finishedSteps, boolean paused) {
        if (paused || inFlight == 0 || finishedSteps != finished) {
            finished = finishedSteps;
            since = nowNanos;
            reported = false;
            return false;
        }
        if (reported || nowNanos - since < timeoutNanos) {
            return false;
        }
        reported = true;
        return true;
    }
}
