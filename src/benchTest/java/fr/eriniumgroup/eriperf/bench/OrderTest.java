package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class OrderTest {
    private static final Order.Rect RECT = new Order.Rect(-3, 5, 12, 20);

    private static long[] sorted(long[] values) {
        long[] copy = values.clone();
        Arrays.sort(copy);
        return copy;
    }

    @Test
    void sameSeedGivesSameOrder() {
        assertArrayEquals(Order.positions(RECT, 42L), Order.positions(RECT, 42L));
    }

    @Test
    void differentSeedsGiveSamePositionsInDifferentOrder() {
        long[] natural = Order.positions(RECT, null);
        long[] first = Order.positions(RECT, 1L);
        long[] second = Order.positions(RECT, 2L);

        assertArrayEquals(sorted(natural), sorted(first));
        assertArrayEquals(sorted(natural), sorted(second));
        assertFalse(Arrays.equals(natural, first));
        assertFalse(Arrays.equals(first, second));
    }

    @Test
    void withoutSeedWalksColumnByColumnWithInclusiveBounds() {
        long[] positions = Order.positions(new Order.Rect(-1, -1, 0, 0), null);

        assertArrayEquals(new long[] {
                Order.pack(-1, -1), Order.pack(-1, 0), Order.pack(0, -1), Order.pack(0, 0)
        }, positions);
    }

    @Test
    void packKeepsNegativeCoordinates() {
        long key = Order.pack(-2000, 1500);

        assertEquals(-2000, Order.x(key));
        assertEquals(1500, Order.z(key));
    }
}
