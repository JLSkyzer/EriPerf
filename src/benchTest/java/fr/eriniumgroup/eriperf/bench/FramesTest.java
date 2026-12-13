package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FramesTest {
    private static final long MS = 1_000_000L;

    private final Frames frames = new Frames();

    /** Rend une image, puis une après chacune des durées données. */
    private long render(long start, int... millis) {
        long now = start;
        frames.frame(now);
        for (int duration : millis) {
            now += duration * MS;
            frames.frame(now);
        }
        return now;
    }

    @Test
    void averageIsFramesOverElapsedTime() {
        frames.begin();
        render(0, 10, 10, 30);

        Frames.Fps fps = frames.end();

        assertEquals(3, fps.images());
        assertEquals(60.0, fps.mean(), 1e-9);
    }

    @Test
    void slowestOnePercentIsAveragedOverItsOwnDuration() {
        frames.begin();
        int[] durations = new int[200];
        java.util.Arrays.fill(durations, 10);
        durations[3] = 40;
        durations[150] = 60;
        render(0, durations);

        // 200 images : les 2 plus lentes, soit 100 ms pour 2 images.
        assertEquals(20.0, frames.end().low1(), 1e-9);
    }

    @Test
    void slowestShareKeepsAtLeastOneFrame() {
        frames.begin();
        render(0, 10, 40, 10);

        assertEquals(25.0, frames.end().low1(), 1e-9);
    }

    @Test
    void framesOutsideAPassAreNotCounted() {
        render(0, 500);
        frames.begin();
        render(1000 * MS, 20);
        assertEquals(1, frames.end().images());
        render(5000 * MS, 500);
        frames.begin();
        render(9000 * MS, 25);

        Frames.Fps fps = frames.end();

        assertEquals(1, fps.images());
        assertEquals(40.0, fps.mean(), 1e-9);
    }

    @Test
    void longPassKeepsEveryFrame() {
        frames.begin();
        int[] durations = new int[5000];
        java.util.Arrays.fill(durations, 5);
        render(0, durations);

        Frames.Fps fps = frames.end();

        assertEquals(5000, fps.images());
        assertEquals(200.0, fps.mean(), 1e-9);
    }

    @Test
    void jsonRoundsToThreeDecimals() {
        frames.begin();
        render(0, 7);

        assertEquals("{\"images\":1,\"moyenne\":142.857,\"lentes1pc\":142.857}", frames.end().toJson().toString());
    }

    @Test
    void passWithoutAnyFrameHasNullRates() {
        frames.begin();
        frames.frame(0);

        Frames.Fps fps = frames.end();

        assertEquals(0, fps.images());
        assertTrue(fps.toJson().get("moyenne").isJsonNull());
        assertTrue(fps.toJson().get("lentes1pc").isJsonNull());
    }
}
