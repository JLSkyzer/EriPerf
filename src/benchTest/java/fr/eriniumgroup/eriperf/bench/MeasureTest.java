package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MeasureTest {
    private static final int PARTIAL = 3;
    private static final int TARGET = 6;
    private static final int LATER = 7;
    private static final Order.Rect RECT = new Order.Rect(0, 0, 0, 1);
    private static final long FIRST = Order.pack(0, 0);
    private static final long SECOND = Order.pack(0, 1);

    private final Map<Long, Integer> disk = new HashMap<>();

    private Measure generation() {
        return new Measure(RECT, true, true, TARGET, disk);
    }

    private static void completeAndSave(Measure measure, long key) {
        measure.completed(key, 1L);
        measure.saved(key, TARGET);
    }

    @Test
    void cleanGenerationPassIsAccepted() {
        Measure measure = generation();
        completeAndSave(measure, FIRST);
        completeAndSave(measure, SECOND);

        assertEquals(2, measure.newChunks());
        assertEquals(2, measure.saves());
        assertEquals(0, measure.rewrittenChunks());
        assertEquals(List.of(), measure.rejections("complet", true));
    }

    /**
     * En solo, le serveur resauvegarde sans arrêt les chunks autour du joueur : ces sauvegardes hors de la passe ne
     * doivent pas relancer l'attente de calme du déchargement.
     */
    @Test
    void savesOutsideTheRectangleAreNotReported() {
        Measure measure = generation();

        assertTrue(measure.saved(FIRST, TARGET));
        assertFalse(measure.saved(Order.pack(40, 40), TARGET));
        assertEquals(1, measure.saves());
    }

    @Test
    void generationPassOverExistingChunkIsRejected() {
        Measure measure = generation();
        measure.loadedFromDisk(FIRST, TARGET);
        completeAndSave(measure, FIRST);
        completeAndSave(measure, SECOND);

        assertEquals(1, measure.newChunks());
        assertEquals(List.of("chunks neufs : 1 sur 2"), measure.rejections("complet", true));
    }

    @Test
    void partlyGeneratedChunkReadBackStillCountsAsNew() {
        Measure measure = generation();
        measure.saved(FIRST, PARTIAL);
        measure.loadedFromDisk(FIRST, PARTIAL);
        completeAndSave(measure, FIRST);
        completeAndSave(measure, SECOND);

        assertEquals(2, measure.newChunks());
        assertEquals(1, measure.rewrittenChunks());
    }

    @Test
    void reloadPassCountsEverySaveAsARewrite() {
        Measure measure = new Measure(RECT, false, true, TARGET, disk);
        for (long key : new long[] {FIRST, SECOND}) {
            measure.loadedFromDisk(key, TARGET);
            completeAndSave(measure, key);
        }

        assertEquals(0, measure.newChunks());
        assertEquals(2, measure.rewrittenChunks());
        assertEquals(List.of(), measure.rejections("complet", true));
    }

    @Test
    void reloadPassThatGeneratesIsRejected() {
        Measure measure = new Measure(RECT, false, true, TARGET, disk);
        measure.loadedFromDisk(FIRST, TARGET);
        completeAndSave(measure, FIRST);
        completeAndSave(measure, SECOND);

        assertEquals(List.of("chunks générés pendant un rechargement : 1"), measure.rejections("complet", true));
    }

    @Test
    void duplicatesAndChunksOutsideTheRectangleAreIgnored() {
        Measure measure = generation();
        completeAndSave(measure, FIRST);
        measure.completed(FIRST, 2L);
        measure.completed(Order.pack(9, 9), 3L);
        measure.saved(Order.pack(9, 9), LATER);

        assertEquals(1, measure.done());
        assertEquals(1, measure.saves());
        assertEquals(0, measure.beyondTarget());
    }

    @Test
    void unfinishedPassOrMissingWriteIsRejected() {
        Measure measure = generation();
        completeAndSave(measure, FIRST);
        measure.completed(SECOND, 1L);

        List<String> reasons = measure.rejections("BLOQUE", false);

        assertTrue(reasons.contains("passe BLOQUE"));
        assertTrue(reasons.contains("chunks écrits sur disque : 1 sur 2"));
        assertTrue(reasons.contains("déchargement incomplet"));
    }

    @Test
    void chunkPushedPastTheTargetIsRejected() {
        Measure measure = generation();
        completeAndSave(measure, FIRST);
        completeAndSave(measure, SECOND);
        measure.saved(SECOND, LATER);

        assertEquals(1, measure.beyondTarget());
        assertEquals(List.of("chunks menés au-delà de l'instantané : 1"), measure.rejections("complet", true));
    }

    @Test
    void warmUpPassIsNeverRejected() {
        Measure measure = new Measure(RECT, true, false, TARGET, disk);

        assertEquals(List.of(), measure.rejections("BLOQUE", false));
    }
}
