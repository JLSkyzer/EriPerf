package fr.eriniumgroup.eriperf.opts.scheduling;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MidTickBudgetTest {
    @Test
    void refusesAnotherTaskOnceTheTickHasSpentItsShare() {
        MidTickBudget budget = new MidTickBudget(5_000_000);
        assertTrue(budget.allows(7));
        budget.spent(4_999_999);
        assertTrue(budget.allows(7));
        budget.spent(1);
        assertFalse(budget.allows(7));
    }

    @Test
    void startsOverOnTheNextTick() {
        MidTickBudget budget = new MidTickBudget(5_000_000);
        assertTrue(budget.allows(7));
        budget.spent(80_000_000);
        assertFalse(budget.allows(7));
        assertTrue(budget.allows(8));
    }

    @Test
    void allowsNothingWithNoShare() {
        assertFalse(new MidTickBudget(0).allows(1));
    }
}
