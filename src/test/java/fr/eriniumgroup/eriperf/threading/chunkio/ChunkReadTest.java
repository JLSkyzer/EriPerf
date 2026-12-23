package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChunkReadTest {
    private static final ChunkPos POS = new ChunkPos(3, -7);

    @Test
    void theGameFindsItOnlyWhileItsOwnStepRuns() {
        ChunkRead read = new ChunkRead(POS, Optional.empty(), null, null, List.of(), null);
        assertNull(ChunkRead.current());
        Object result = read.finish(tag -> {
            assertSame(read, ChunkRead.current());
            return "done";
        });
        assertEquals("done", result);
        assertNull(ChunkRead.current());
    }

    @Test
    void aFailedReadIsThrownInsteadOfRunningTheGamesStep() {
        IllegalStateException cause = new IllegalStateException("broken section");
        ChunkRead read = new ChunkRead(POS, null, null, cause, List.of(), null);
        List<String> ran = new ArrayList<>();
        ChunkReadFailure failure = assertThrows(ChunkReadFailure.class, () -> read.finish(tag -> ran.add("x")));
        assertSame(cause, failure.getCause());
        assertEquals(List.of(), ran);
    }

    @Test
    void theDeferredActionsRunWhenTheChunkIsTaken() {
        List<String> ran = new ArrayList<>();
        ChunkRead read = new ChunkRead(POS, Optional.empty(), null, null,
                List.of(() -> ran.add("poi"), () -> ran.add("event")), null);
        assertNull(read.take());
        assertEquals(List.of("poi", "event"), ran);
    }

    @Test
    void aFailingDeferredActionIsALoadFailureToo() {
        IllegalStateException cause = new IllegalStateException("capability");
        ChunkRead read = new ChunkRead(POS, Optional.empty(), null, null, List.of(() -> {
            throw cause;
        }), null);
        assertSame(cause, assertThrows(ChunkReadFailure.class, read::take).getCause());
    }

    @Test
    void theFailureIsFoundBehindTheFutureWrapping() {
        ChunkReadFailure failure = new ChunkReadFailure(POS, null, new RuntimeException());
        assertSame(failure, ChunkReadFailure.find(new java.util.concurrent.CompletionException(failure)));
        assertSame(failure, ChunkReadFailure.find(failure));
        assertNull(ChunkReadFailure.find(new java.util.concurrent.CompletionException(new RuntimeException())));
    }
}
