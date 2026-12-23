package fr.eriniumgroup.eriperf.threading.chunkio;

import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

/** A chunk in generation that was told, when loaded, to find out whether old chunks lie around it. */
public interface BlendingAware {
    /** Null when nobody asked: the game then looks for itself. */
    @Nullable
    CompletableFuture<Boolean> eriperf$needBlending();

    void eriperf$setNeedBlending(CompletableFuture<Boolean> needBlending);
}
