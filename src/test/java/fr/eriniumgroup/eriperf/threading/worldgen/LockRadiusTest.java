package fr.eriniumgroup.eriperf.threading.worldgen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LockRadiusTest {
    /** Status index asked of a neighbour at each distance from a full chunk, as in the game: full, initialize_light, carvers, biomes, structure_starts. */
    private static final int[] BY_DISTANCE = {11, 8, 6, 3, 1, 1, 1, 1, 1, 1, 1, 1};
    private static final int BIOMES = 3;

    private static int radius(int range, int distance) {
        return LockRadius.reduced(range, distance, d -> d < BY_DISTANCE.length ? BY_DISTANCE[d] : 0, BIOMES);
    }

    @Test
    void aStepWithoutNeighboursLocksItsChunkOnly() {
        assertEquals(0, radius(0, 0));
    }

    @Test
    void featuresLockTheChunksTheyWriteInto() {
        assertEquals(1, radius(8, 1));
    }

    @Test
    void stepsThatOnlyReadDistantStructuresLockTheirChunkOnly() {
        assertEquals(0, radius(8, 2));
    }

    @Test
    void theRadiusNeverExceedsTheRange() {
        assertEquals(1, radius(1, 0));
    }
}
