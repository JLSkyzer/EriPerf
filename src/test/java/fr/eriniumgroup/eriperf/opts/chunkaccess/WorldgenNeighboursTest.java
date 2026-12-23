package fr.eriniumgroup.eriperf.opts.chunkaccess;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldgenNeighboursTest {
    @Test
    void theListOfNeighboursIsReadRowByRow() {
        assertEquals(0, WorldgenNeighbours.indexOf(0, 0, 9));
        assertEquals(2, WorldgenNeighbours.indexOf(2, 0, 9));
        assertEquals(3, WorldgenNeighbours.indexOf(0, 1, 9));
        assertEquals(8, WorldgenNeighbours.indexOf(2, 2, 9));
        assertEquals(0, WorldgenNeighbours.indexOf(0, 0, 1));
    }

    @Test
    void aChunkOutsideTheSquareIsNotOneOfThem() {
        assertEquals(-1, WorldgenNeighbours.indexOf(3, 0, 9));
        assertEquals(-1, WorldgenNeighbours.indexOf(0, 3, 9));
        assertEquals(-1, WorldgenNeighbours.indexOf(-1, 1, 9));
        assertEquals(-1, WorldgenNeighbours.indexOf(1, -1, 9));
    }
}
