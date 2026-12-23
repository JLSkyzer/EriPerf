/*
 * Ported from C2ME (c2me-base, NeighborLockingTask), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** A step that runs once none of its chunks is used by another, and holds them until its future is done. */
public final class NeighborLockingTask<T> implements ScheduledTask {
    private final SchedulingManager manager;
    private final long center;
    private final long[] locks;
    private final Supplier<CompletableFuture<T>> action;
    private final boolean async;
    private final CompletableFuture<T> future = new CompletableFuture<>();

    public NeighborLockingTask(SchedulingManager manager, long center, long[] locks,
                               Supplier<CompletableFuture<T>> action, boolean async) {
        this.manager = manager;
        this.center = center;
        this.locks = locks;
        this.action = action;
        this.async = async;
        manager.enqueue(this);
    }

    @Override
    public boolean tryPrepare() {
        NeighborLockingManager locking = manager.locks();
        for (long pos : locks) {
            if (locking.isLocked(pos)) {
                locking.addReleaseListener(pos, () -> manager.enqueue(this));
                return false;
            }
        }
        for (long pos : locks) {
            locking.acquireLock(pos);
        }
        return true;
    }

    @Override
    public void runTask(Runnable postAction) {
        CompletableFuture<T> work;
        try {
            work = action.get();
        } catch (Throwable t) {
            // C2ME lets this through, and the chunks stay locked for good.
            work = CompletableFuture.failedFuture(t);
        }
        work.whenCompleteAsync((result, error) -> {
            manager.thread().execute(() -> {
                for (long pos : locks) {
                    manager.locks().releaseLock(pos);
                }
                // Releasing queues the steps that waited for these chunks: pick the next one after they are back.
                manager.thread().execute(postAction);
            });
            if (error != null) {
                future.completeExceptionally(error);
            } else {
                future.complete(result);
            }
        }, manager.completion());
    }

    @Override
    public long centerPos() {
        return center;
    }

    @Override
    public boolean isAsync() {
        return async;
    }

    public CompletableFuture<T> getFuture() {
        return future;
    }
}
