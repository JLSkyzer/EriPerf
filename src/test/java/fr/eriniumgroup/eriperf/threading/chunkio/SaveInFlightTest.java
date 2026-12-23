package fr.eriniumgroup.eriperf.threading.chunkio;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SaveInFlightTest {
    @Test
    void whoeverWaitsIsFreedBeforeTheDelayedActionsRun() {
        SaveInFlight save = new SaveInFlight(null, null);
        List<String> seen = new ArrayList<>();
        save.done.thenRun(() -> seen.add("done"));
        save.after(() -> seen.add("unload"));
        save.finish();
        assertEquals(List.of("done", "unload"), seen);
    }

    @Test
    void aFailingActionIsReportedAndTheOthersStillRun() {
        SaveInFlight save = new SaveInFlight(null, null);
        List<String> seen = new ArrayList<>();
        IllegalStateException broken = new IllegalStateException("setRemoved");
        save.after(() -> {
            throw broken;
        });
        save.after(() -> seen.add("next"));
        List<Throwable> reported = new ArrayList<>();
        save.onFailure(reported::add);
        save.finish();
        assertEquals(List.of("next"), seen);
        assertEquals(List.of(broken), reported);
    }
}
