package fr.eriniumgroup.eriperf.threading.chunkio;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The chunk saves still being prepared, by chunk. A chunk asked again must wait for its own, or it would be read as it
 * was before; a full save and the server's stop must wait for all of them. C2ME has no such wait when loading.
 */
public final class PendingSaves {
    private final Map<Long, CompletableFuture<Void>> pending = new ConcurrentHashMap<>();

    /** Records a save; a load of the same chunk now waits for it and for any older one, failed or not. */
    public void add(long pos, CompletableFuture<?> save) {
        CompletableFuture<Void> done = save.handle((result, error) -> null);
        CompletableFuture<Void> all = pending.merge(pos, done, (older, newer) -> CompletableFuture.allOf(older, newer));
        all.whenComplete((result, error) -> pending.remove(pos, all));
    }

    /** Completes once no save of this chunk is on its way; already complete when there is none. */
    public CompletableFuture<Void> after(long pos) {
        CompletableFuture<Void> save = pending.get(pos);
        return save == null ? CompletableFuture.completedFuture(null) : save;
    }

    /**
     * Loads asked from now on no longer wait for this chunk's save; those already waiting still do. For the moment the
     * save is being finished on the server thread: code it calls may ask for the chunk, and would wait for itself.
     */
    public void forget(long pos) {
        pending.remove(pos);
    }

    public boolean isEmpty() {
        return pending.isEmpty();
    }
}
