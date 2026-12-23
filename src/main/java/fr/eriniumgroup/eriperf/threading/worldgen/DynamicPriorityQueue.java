/*
 * Ported from C2ME (c2me-base, DynamicPriorityQueue), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;

/** A queue with a fixed number of priorities, lowest first, whose elements can change priority. Not thread safe. */
public final class DynamicPriorityQueue<E> {
    private final ObjectLinkedOpenHashSet<E>[] priorities;
    private final Object2IntMap<E> priorityOf = new Object2IntOpenHashMap<>();
    private int lowest = 0;

    @SuppressWarnings("unchecked")
    public DynamicPriorityQueue(int priorityCount) {
        this.priorities = new ObjectLinkedOpenHashSet[priorityCount];
        for (int i = 0; i < priorityCount; i++) {
            this.priorities[i] = new ObjectLinkedOpenHashSet<>();
        }
    }

    public void enqueue(E element, int priority) {
        if (priorityOf.containsKey(element)) {
            throw new IllegalArgumentException("Element already in queue");
        }
        priorities[priority].add(element);
        priorityOf.put(element, priority);
        lowest = Math.min(lowest, priority);
    }

    /** Ignored when the element is not waiting anymore. */
    public void changePriority(E element, int priority) {
        if (!priorityOf.containsKey(element) || priorityOf.getInt(element) == priority) {
            return;
        }
        priorities[priorityOf.getInt(element)].remove(element);
        priorities[priority].add(element);
        priorityOf.put(element, priority);
        lowest = Math.min(lowest, priority);
    }

    /** Ignored when the element is not waiting. */
    public void remove(E element) {
        if (priorityOf.containsKey(element)) {
            priorities[priorityOf.removeInt(element)].remove(element);
        }
    }

    /** The first element of the lowest priority, or null. */
    public E dequeue() {
        while (lowest < priorities.length) {
            if (priorities[lowest].isEmpty()) {
                lowest++;
                continue;
            }
            E element = priorities[lowest].removeFirst();
            priorityOf.removeInt(element);
            return element;
        }
        return null;
    }
}
