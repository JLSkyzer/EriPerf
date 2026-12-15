package fr.eriniumgroup.eriperf.base;

import java.util.Locale;

/**
 * Number of worker threads, fixed at startup. The {@code c2me} formula is C2ME's default expression
 * (MIT, Copyright (c) 2021-2024 ishland) without its OpenJ9 branch; {@code eriperf} asks less memory per thread.
 */
public record ThreadCount(int threads, String reason) {
    public enum Formula {
        ERIPERF, C2ME
    }

    public record Machine(int cpus, double memGb, boolean client, boolean windows) {
    }

    /** A JVM started with -Xmx4G can report a bit less than 4 GiB. */
    private static final double FOUR_GIGABYTES = 3.5;

    /**
     * @param configured {@code threads.count} from the config, 0 to use the formula
     */
    public static ThreadCount compute(long configured, Formula formula, Machine machine) {
        if (configured > 0) {
            return new ThreadCount((int) configured, "threads.count");
        }
        double processors = machine.cpus() / (machine.windows() ? 1.6 : 1.2) - 2;
        double memory = switch (formula) {
            case C2ME -> (machine.memGb() - (machine.client() ? 1.2 : 0.6)) / 1.2;
            case ERIPERF -> machine.memGb() - (machine.client() ? 1.0 : 0.5);
        };
        double value = Math.min(processors, memory) - (machine.client() ? 2 : 0);
        if (formula == Formula.ERIPERF && machine.cpus() >= 8 && machine.memGb() >= FOUR_GIGABYTES) {
            value = Math.max(value, 3);
        }
        return new ThreadCount((int) Math.max(1, value), String.format(Locale.ROOT,
                "%s formula: %d processors, %.1f GB max memory, %s", formula.name().toLowerCase(Locale.ROOT),
                machine.cpus(), machine.memGb(), machine.client() ? "client" : "dedicated server"));
    }
}
