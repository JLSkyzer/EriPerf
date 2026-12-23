package fr.eriniumgroup.eriperf.threading.chunkio;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MainThreadActionsTest {
    @Test
    void runsAtOnceWithoutACollection() {
        List<String> seen = new ArrayList<>();
        MainThreadActions.runOrDefer(() -> seen.add("now"));
        assertEquals(List.of("now"), seen);
    }

    @Test
    void defersWhileCollectingAndKeepsTheOrder() {
        List<String> seen = new ArrayList<>();
        List<Runnable> deferred = new ArrayList<>();
        String result = MainThreadActions.collect(deferred, () -> {
            MainThreadActions.runOrDefer(() -> seen.add("poi"));
            MainThreadActions.runOrDefer(() -> seen.add("caps"));
            MainThreadActions.runOrDefer(() -> seen.add("event"));
            return "chunk";
        });
        assertEquals("chunk", result);
        assertEquals(List.of(), seen);
        MainThreadActions.run(deferred);
        assertEquals(List.of("poi", "caps", "event"), seen);
    }

    @Test
    void aFailureStopsTheRestAndIsSeenByTheCaller() {
        List<String> seen = new ArrayList<>();
        List<Runnable> deferred = List.of(() -> {
            throw new IllegalStateException("broken capability");
        }, () -> seen.add("after"));
        assertThrows(IllegalStateException.class, () -> MainThreadActions.run(deferred));
        assertEquals(List.of(), seen);
    }

    @Test
    void theCollectionEndsWithTheSupplierEvenWhenItThrows() {
        assertThrows(IllegalStateException.class, () -> MainThreadActions.collect(new ArrayList<>(), () -> {
            throw new IllegalStateException("bad data");
        }));
        List<String> seen = new ArrayList<>();
        MainThreadActions.runOrDefer(() -> seen.add("now"));
        assertEquals(List.of("now"), seen);
    }

    @Test
    void anotherThreadIsNotAffected() {
        MainThreadActions.collect(new ArrayList<>(), () -> {
            List<String> seen = new ArrayList<>();
            CompletableFuture.runAsync(() -> MainThreadActions.runOrDefer(() -> seen.add("other"))).join();
            assertEquals(List.of("other"), seen);
            return null;
        });
    }
}
