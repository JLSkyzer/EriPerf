package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ForeignLoadTest {
    @Test
    void usualGapOfADedicatedServerIsAccepted() {
        assertNull(Measure.foreignLoad(0.272, 0.252, false));
    }

    @Test
    void passDisturbedByAnotherProgramIsRejected() {
        assertEquals("charge extérieure au jeu : 58 % de la machine", Measure.foreignLoad(0.766, 0.189, false));
        // La plus petite perturbation observée : 6 % de débit en moins.
        assertEquals("charge extérieure au jeu : 7 % de la machine", Measure.foreignLoad(0.303, 0.233, false));
    }

    @Test
    void soloKeepsItsLargerUsualGap() {
        assertNull(Measure.foreignLoad(0.462, 0.400, true));
        assertEquals("charge extérieure au jeu : 11 % de la machine", Measure.foreignLoad(0.508, 0.399, true));
    }

    @Test
    void missingReadingsRejectNothing() {
        // La première lecture de charge de la JVM peut être négative (indisponible).
        assertNull(Measure.foreignLoad(0.2, -1.0, false));
        assertNull(Measure.foreignLoad(-1.0, 0.2, false));
    }
}
