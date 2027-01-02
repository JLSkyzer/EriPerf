package fr.eriniumgroup.eriperf.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShortcutCheckTest {
    @Test
    void countsWhatItComparedAndSaysEachDifferenceOnlyUpToALimit() {
        List<String> log = new ArrayList<>();
        ShortcutCheck check = new ShortcutCheck("fluids", log::add);

        for (int i = 0; i < 100; i++) {
            check.same(true, () -> "never built");
        }
        for (int i = 0; i < 50; i++) {
            int at = i;
            check.same(false, () -> "pig at " + at);
        }

        assertEquals("fluids: 150 compared, 50 different", check.summary());
        assertEquals(ShortcutCheck.LOGGED, log.size());
        assertTrue(log.get(0).contains("pig at 0"));
    }
}
