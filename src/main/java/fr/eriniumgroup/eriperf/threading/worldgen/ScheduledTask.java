/*
 * Ported from C2ME (c2me-base, ScheduledTask), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

/** A generation step waiting for its turn. Called on the scheduler thread only. */
public interface ScheduledTask {
    /** Takes what the step needs; false when it cannot yet, the task then coming back by itself. */
    boolean tryPrepare();

    /** Starts the step; {@code postAction} is run on the scheduler thread once it is over. */
    void runTask(Runnable postAction);

    long centerPos();

    /** True for a step that does not count against the number of steps running at once. */
    boolean isAsync();
}
