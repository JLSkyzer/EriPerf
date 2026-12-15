package fr.eriniumgroup.eriperf.base;

import fr.eriniumgroup.eriperf.base.ThreadCount.Formula;
import fr.eriniumgroup.eriperf.base.ThreadCount.Machine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThreadCountTest {
    private static int threads(Formula formula, int cpus, double memGb, boolean client, boolean windows) {
        return ThreadCount.compute(0, formula, new Machine(cpus, memGb, client, windows)).threads();
    }

    @Test
    void c2meFormulaGivesWhatC2meGives() {
        // Exemples calculés depuis la formule d'origine : client Windows à 16 processeurs logiques.
        assertEquals(1, threads(Formula.C2ME, 16, 4, true, true));
        assertEquals(3, threads(Formula.C2ME, 16, 8, true, true));
        assertEquals(6, threads(Formula.C2ME, 16, 8, false, true));
    }

    @Test
    void defaultFormulaGivesAtLeastThreeThreadsFromFourGigabytesAndEightProcessors() {
        for (boolean client : new boolean[]{true, false}) {
            for (boolean windows : new boolean[]{true, false}) {
                for (int cpus : new int[]{8, 12, 16, 64}) {
                    // Une JVM à -Xmx4G annonce parfois un peu moins de 4 Go.
                    for (double mem : new double[]{3.6, 4, 8}) {
                        assertTrue(threads(Formula.ERIPERF, cpus, mem, client, windows) >= 3,
                                cpus + " cpus " + mem + " Go client=" + client + " windows=" + windows);
                    }
                }
            }
        }
    }

    @Test
    void defaultFormulaIsNeverMoreSevereThanC2meAndNeverBelowOne() {
        for (int cpus = 1; cpus <= 64; cpus++) {
            for (int mem = 1; mem <= 64; mem++) {
                for (boolean client : new boolean[]{true, false}) {
                    int ours = threads(Formula.ERIPERF, cpus, mem, client, true);
                    assertTrue(ours >= threads(Formula.C2ME, cpus, mem, client, true), cpus + " " + mem);
                    assertTrue(ours >= 1 && ours <= cpus, cpus + " " + mem + " -> " + ours);
                }
            }
        }
    }

    @Test
    void configuredNumberWinsAndTheReasonSaysWhereItComesFrom() {
        ThreadCount forced = ThreadCount.compute(5, Formula.ERIPERF, new Machine(2, 1, true, true));
        ThreadCount computed = ThreadCount.compute(0, Formula.ERIPERF, new Machine(16, 8, false, true));

        assertEquals(5, forced.threads());
        assertTrue(forced.reason().contains("threads.count"), forced.reason());
        assertTrue(computed.reason().contains("16") && computed.reason().contains("eriperf"), computed.reason());
    }
}
