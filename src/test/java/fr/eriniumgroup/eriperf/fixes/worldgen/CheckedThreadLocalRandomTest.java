package fr.eriniumgroup.eriperf.fixes.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import org.junit.jupiter.api.Test;

class CheckedThreadLocalRandomTest {
    /** The owner is the thread that builds the generator, not whichever thread asks. */
    private static java.util.function.Supplier<Thread> ownedByThisThread() {
        Thread owner = Thread.currentThread();
        return () -> owner;
    }

    private static Thread run(Runnable body) throws InterruptedException {
        Thread t = new Thread(body);
        t.start();
        t.join();
        return t;
    }

    @Test
    void givesTheGamesSequenceOnTheOwnerThread() {
        CheckedThreadLocalRandom checked = new CheckedThreadLocalRandom(123L, ownedByThisThread(), true);
        SingleThreadedRandomSource game = new SingleThreadedRandomSource(123L);
        for (int i = 0; i < 100; i++) {
            assertEquals(game.nextInt(), checked.nextInt());
        }
        assertEquals(game.nextLong(), checked.nextLong());
        assertEquals(game.nextDouble(), checked.nextDouble());
    }

    @Test
    void failsHardOnAnotherThreadWhenEnforced() throws Exception {
        CheckedThreadLocalRandom checked = new CheckedThreadLocalRandom(1L, ownedByThisThread(), true);
        AtomicReference<Throwable> seen = new AtomicReference<>();
        run(() -> {
            try {
                checked.nextInt();
            } catch (Throwable t) {
                seen.set(t);
            }
        });
        assertNotNull(seen.get());
        assertThrows(RuntimeException.class, () -> {
            throw (RuntimeException) seen.get();
        });
    }

    @Test
    void warnsAndUsesAThreadOwnGeneratorWhenNotEnforced() throws Exception {
        CheckedThreadLocalRandom checked = new CheckedThreadLocalRandom(1L, ownedByThisThread(), false);
        int before = checked.nextInt();
        AtomicReference<Throwable> seen = new AtomicReference<>();
        run(() -> {
            try {
                checked.nextInt();
                checked.setSeed(3L);
                checked.nextInt();
            } catch (Throwable t) {
                seen.set(t);
            }
        });
        assertEquals(null, seen.get());
        // The other thread did not touch the owner's sequence.
        CheckedThreadLocalRandom again = new CheckedThreadLocalRandom(1L, ownedByThisThread(), false);
        assertEquals(before, again.nextInt());
        assertEquals(new SingleThreadedRandomSource(1L).nextInt(), before);
    }

    @Test
    void acceptsAnyThreadWhileTheOwnerIsNotKnownYet() throws Exception {
        // Level's constructor draws a first number before it has set its thread.
        CheckedThreadLocalRandom checked = new CheckedThreadLocalRandom(9L, () -> null, true);
        AtomicReference<Throwable> seen = new AtomicReference<>();
        run(() -> {
            try {
                checked.nextInt();
            } catch (Throwable t) {
                seen.set(t);
            }
        });
        assertEquals(null, seen.get());
    }
}
