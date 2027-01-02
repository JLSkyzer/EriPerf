package fr.eriniumgroup.eriperf.base;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** What a shortcut answers, compared with what the game would have found. Used by {@link Shortcuts}. */
public final class ShortcutCheck {
    static final int LOGGED = 20;
    private static final long FIRST_REPORT = 10_000;
    private static final long REPORT_EVERY = 1_000_000;

    private final String name;
    private final Consumer<String> log;
    private final AtomicLong compared = new AtomicLong();
    private final AtomicLong different = new AtomicLong();

    ShortcutCheck(String name, Consumer<String> log) {
        this.name = name;
        this.log = log;
    }

    public void same(boolean same, Supplier<String> where) {
        if (!same && different.incrementAndGet() <= LOGGED) {
            log.accept(name + " DIFFERENT: " + where.get());
        }
        long count = compared.incrementAndGet();
        if (count == FIRST_REPORT || count % REPORT_EVERY == 0) {
            log.accept(summary());
        }
    }

    String summary() {
        return name + ": " + compared + " compared, " + different + " different";
    }
}
