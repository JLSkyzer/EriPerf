package fr.eriniumgroup.eriperf.threading.worldgen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DynamicPriorityQueueTest {
    @Test
    void aRemovedElementIsNotHandedOut() {
        DynamicPriorityQueue<String> queue = new DynamicPriorityQueue<>(4);
        queue.enqueue("near", 0);
        queue.enqueue("far", 3);

        queue.remove("near");
        queue.remove("never added");

        assertEquals("far", queue.dequeue());
        assertNull(queue.dequeue());
    }
}
