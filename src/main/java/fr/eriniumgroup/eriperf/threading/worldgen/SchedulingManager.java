/*
 * Ported from C2ME (c2me-base, SchedulingManager), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArraySet;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.Executor;

/**
 * Orders the generation steps of one level: the closest ticket level first, and before that what the server thread is
 * waiting for, no more than so many at once. Everything here runs on one scheduler thread; the public methods can be
 * called from anywhere.
 */
public final class SchedulingManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf");
    private static final int SYNC_LOAD_RADIUS = 8;

    private final Executor thread;
    private final Executor completion;
    private final int maxRunning;
    private final int lastPriority;
    private final DynamicPriorityQueue<ScheduledTask> queue;
    private final Long2ReferenceOpenHashMap<Set<ScheduledTask>> waiting = new Long2ReferenceOpenHashMap<>();
    private final Long2IntOpenHashMap levels = new Long2IntOpenHashMap();
    private final NeighborLockingManager locks = new NeighborLockingManager();
    private ChunkPos syncLoad;
    private int running;
    private boolean scheduling;

    /**
     * @param thread     the single thread that keeps the queue and the locks
     * @param completion where the steps that depend on a finished one are started
     * @param priorities one more than the highest ticket level
     */
    public SchedulingManager(Executor thread, Executor completion, int maxRunning, int priorities) {
        this.thread = thread;
        this.completion = completion;
        this.maxRunning = maxRunning;
        this.lastPriority = priorities - 1;
        this.queue = new DynamicPriorityQueue<>(priorities);
        this.levels.defaultReturnValue(lastPriority);
    }

    public void enqueue(ScheduledTask task) {
        thread.execute(() -> {
            if (task.isAsync()) {
                // C2ME also counts these as they end, which widens the limit a little more each time.
                start(task, this::schedule);
            } else {
                queue.enqueue(task, priority(task.centerPos()));
                waiting.computeIfAbsent(task.centerPos(), unused -> new ReferenceArraySet<>()).add(task);
                schedule();
            }
        });
    }

    public void updatePriorityFromLevel(long pos, int level) {
        thread.execute(() -> {
            if (levels.get(pos) == Math.min(level, lastPriority)) {
                return;
            }
            if (level < lastPriority) {
                levels.put(pos, level);
            } else {
                levels.remove(pos);
            }
            reprioritize(pos);
        });
    }

    /** The chunk the server thread is blocked on, or null. */
    public void setCurrentSyncLoad(ChunkPos pos) {
        thread.execute(() -> {
            ChunkPos last = syncLoad;
            syncLoad = null;
            if (last != null) {
                reprioritizeAround(last);
            }
            if (pos != null) {
                syncLoad = pos;
                reprioritizeAround(pos);
            }
        });
    }

    NeighborLockingManager locks() {
        return locks;
    }

    Executor thread() {
        return thread;
    }

    Executor completion() {
        return completion;
    }

    private int priority(long pos) {
        int priority = levels.get(pos);
        if (syncLoad != null) {
            int distance = Math.max(Math.abs(ChunkPos.getX(pos) - syncLoad.x), Math.abs(ChunkPos.getZ(pos) - syncLoad.z));
            if (distance <= SYNC_LOAD_RADIUS) {
                priority = Math.min(priority, distance);
            }
        }
        return priority;
    }

    private void reprioritize(long pos) {
        Set<ScheduledTask> tasks = waiting.get(pos);
        if (tasks != null) {
            int priority = priority(pos);
            for (ScheduledTask task : tasks) {
                queue.changePriority(task, priority);
            }
        }
    }

    private void reprioritizeAround(ChunkPos center) {
        for (int x = -SYNC_LOAD_RADIUS; x <= SYNC_LOAD_RADIUS; x++) {
            for (int z = -SYNC_LOAD_RADIUS; z <= SYNC_LOAD_RADIUS; z++) {
                reprioritize(ChunkPos.asLong(center.x + x, center.z + z));
            }
        }
    }

    private void schedule() {
        // A step can end while being started (an executor running in place): the loop below goes on by itself.
        if (scheduling) {
            return;
        }
        scheduling = true;
        try {
            ScheduledTask task;
            while (running < maxRunning && (task = queue.dequeue()) != null) {
                forget(task);
                // A step whose chunks are taken waits aside; C2ME stops here, and the ones behind it wait too.
                if (start(task, () -> {
                    running--;
                    schedule();
                })) {
                    running++;
                }
            }
        } finally {
            scheduling = false;
        }
    }

    private boolean start(ScheduledTask task, Runnable postAction) {
        try {
            if (!task.tryPrepare()) {
                return false;
            }
            task.runTask(postAction);
            return true;
        } catch (Throwable t) {
            LOGGER.error("Failed to start a generation step at {}", new ChunkPos(task.centerPos()), t);
            return false;
        }
    }

    private void forget(ScheduledTask task) {
        Set<ScheduledTask> tasks = waiting.get(task.centerPos());
        if (tasks != null) {
            tasks.remove(task);
            if (tasks.isEmpty()) {
                waiting.remove(task.centerPos());
            }
        }
    }
}
