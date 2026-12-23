package fr.eriniumgroup.eriperf.threading.chunkio;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PendingSavesTest {
    private final PendingSaves saves = new PendingSaves();

    @Test
    void nothingPendingAtFirst() {
        assertTrue(saves.isEmpty());
        assertTrue(saves.after(1L).isDone());
    }

    @Test
    void aLoadWaitsForTheSaveOfItsChunkOnly() {
        CompletableFuture<Void> save = new CompletableFuture<>();
        saves.add(1L, save);
        CompletableFuture<Void> same = saves.after(1L);
        assertFalse(same.isDone());
        assertTrue(saves.after(2L).isDone());
        save.complete(null);
        assertTrue(same.isDone());
        assertTrue(saves.isEmpty());
    }

    @Test
    void aFailedSaveDoesNotBlockTheLoad() {
        CompletableFuture<Void> save = new CompletableFuture<>();
        saves.add(1L, save);
        CompletableFuture<Void> load = saves.after(1L);
        save.completeExceptionally(new IllegalStateException());
        assertTrue(load.isDone());
        assertFalse(load.isCompletedExceptionally());
        assertTrue(saves.isEmpty());
    }

    @Test
    void theEndOfAnOlderSaveDoesNotForgetTheNewerOne() {
        CompletableFuture<Void> first = new CompletableFuture<>();
        CompletableFuture<Void> second = new CompletableFuture<>();
        saves.add(1L, first);
        saves.add(1L, second);
        CompletableFuture<Void> load = saves.after(1L);
        first.complete(null);
        assertFalse(saves.isEmpty());
        assertFalse(load.isDone());
        second.complete(null);
        assertTrue(load.isDone());
        assertTrue(saves.isEmpty());
    }

    @Test
    void aForgottenSaveIsNotWaitedForAnymoreButThoseAlreadyWaitingStillDo() {
        CompletableFuture<Void> save = new CompletableFuture<>();
        saves.add(1L, save);
        CompletableFuture<Void> waiting = saves.after(1L);
        saves.forget(1L);
        assertTrue(saves.after(1L).isDone());
        assertTrue(saves.isEmpty());
        assertFalse(waiting.isDone());
        save.complete(null);
        assertTrue(waiting.isDone());
    }

    @Test
    void theNewerSaveAlsoWaitsForTheOlderOne() {
        CompletableFuture<Void> first = new CompletableFuture<>();
        CompletableFuture<Void> second = CompletableFuture.completedFuture(null);
        saves.add(1L, first);
        saves.add(1L, second);
        assertFalse(saves.after(1L).isDone());
        first.complete(null);
        assertEquals(true, saves.after(1L).isDone());
    }
}
