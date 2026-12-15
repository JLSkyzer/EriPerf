package fr.eriniumgroup.eriperf.base.counters;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The last events, kept in memory and written to the log when something goes wrong. */
public final class EventRing {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private record Event(LocalTime time, String thread, String what, String dimension, int x, int z) {
    }

    private final Event[] events;
    private long added;

    public EventRing(int capacity) {
        events = new Event[capacity];
    }

    public void add(String what, String dimension, int x, int z) {
        Event event = new Event(LocalTime.now(), Thread.currentThread().getName(), what, dimension, x, z);
        synchronized (this) {
            events[(int) (added++ % events.length)] = event;
        }
    }

    public synchronized void clear() {
        Arrays.fill(events, null);
        added = 0;
    }

    /** Oldest first. */
    public synchronized List<String> snapshot() {
        List<String> lines = new ArrayList<>();
        for (long i = Math.max(0, added - events.length); i < added; i++) {
            Event event = events[(int) (i % events.length)];
            lines.add(TIME.format(event.time) + " " + event.what + " " + event.dimension + " [" + event.x + ", "
                    + event.z + "] on " + event.thread);
        }
        return lines;
    }
}
