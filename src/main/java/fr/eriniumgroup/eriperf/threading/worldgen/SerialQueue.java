package fr.eriniumgroup.eriperf.threading.worldgen;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/** Runs the steps given to it one at a time, in order, whether the one before succeeded or not. */
public final class SerialQueue {
    private CompletableFuture<?> last = CompletableFuture.completedFuture(null);

    public synchronized <T> CompletableFuture<T> run(Supplier<CompletableFuture<T>> action, Executor executor) {
        CompletableFuture<T> result = last.handle((value, error) -> null)
                .thenComposeAsync(unused -> action.get(), executor);
        last = result;
        return result;
    }
}
