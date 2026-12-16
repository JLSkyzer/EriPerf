package fr.eriniumgroup.eriperf.fixes.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

class CFUtilTest {
    @Test
    void returnsTheValueOfADoneFuture() {
        assertEquals("a", CFUtil.join(CompletableFuture.completedFuture("a")));
    }

    @Test
    void waitsForAFutureCompletedLaterByAnotherThread() throws Exception {
        CompletableFuture<Integer> future = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                return;
            }
            future.complete(7);
        });
        t.start();
        assertEquals(7, CFUtil.join(future));
        t.join();
    }

    @Test
    void throwsLikeJoinWhenTheFutureFailed() {
        CompletableFuture<Integer> future = CompletableFuture.failedFuture(new IllegalStateException("x"));
        CompletionException e = assertThrows(CompletionException.class, () -> CFUtil.join(future));
        assertEquals("x", e.getCause().getMessage());
    }
}
