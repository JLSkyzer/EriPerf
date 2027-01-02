package fr.eriniumgroup.eriperf.client.ambient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AmbientBiomesTest {
    private final Set<String> withParticles = new HashSet<>();
    private int sectionsRead;
    private final AmbientBiomes<String> biomes = new AmbientBiomes<>((x, y, z) -> {
        sectionsRead++;
        String section = x + "," + y + "," + z;
        return withParticles.contains(section) ? null : section;
    });

    /** The game picks the biome among the cells of 4 blocks at (block - 2) / 4 and the one after, on each axis. */
    private boolean gameMayPickParticles(int x, int y, int z) {
        for (int cell = 0; cell < 8; cell++) {
            int cellX = Math.floorDiv(x - 2, 4) + (cell & 1);
            int cellY = Math.floorDiv(y - 2, 4) + (cell >> 1 & 1);
            int cellZ = Math.floorDiv(z - 2, 4) + (cell >> 2);
            if (withParticles.contains(Math.floorDiv(cellX, 4) + "," + Math.floorDiv(cellY, 4) + ","
                    + Math.floorDiv(cellZ, 4))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void asksTheGameExactlyWhereAParticleIsPossible() {
        Random random = new Random(3);
        for (int round = 0; round < 200; round++) {
            withParticles.clear();
            int centreX = random.nextInt(2000) - 1000;
            int centreY = random.nextInt(300) - 60;
            int centreZ = random.nextInt(2000) - 1000;
            for (int i = 0; i < 20; i++) {
                withParticles.add(((centreX >> 4) + random.nextInt(7) - 3) + "," + ((centreY >> 4) + random.nextInt(7) - 3)
                        + "," + ((centreZ >> 4) + random.nextInt(7) - 3));
            }
            biomes.startAround(centreX, centreY, centreZ);
            for (int i = 0; i < 500; i++) {
                int x = centreX + random.nextInt(63) - 31;
                int y = centreY + random.nextInt(63) - 31;
                int z = centreZ + random.nextInt(63) - 31;
                assertEquals(gameMayPickParticles(x, y, z), biomes.withoutParticles(x, y, z) == null,
                        x + " " + y + " " + z);
            }
        }
    }

    @Test
    void readsEachSectionOnceUntilTheNextStart() {
        biomes.startAround(8, 8, 8);
        for (int i = 0; i < 50; i++) {
            assertEquals("0,0,0", biomes.withoutParticles(8, 8, 8));
        }
        assertEquals(1, sectionsRead);

        withParticles.add("0,0,0");
        assertNotNull(biomes.withoutParticles(8, 8, 8));
        biomes.startAround(8, 8, 8);
        assertNull(biomes.withoutParticles(8, 8, 8));
        assertEquals(2, sectionsRead);
    }

    @Test
    void leavesTheRestToTheGame() {
        assertNull(biomes.withoutParticles(8, 8, 8), "before the first start");
        biomes.startAround(8, 8, 8);
        assertNull(biomes.withoutParticles(200, 8, 8), "a mod looks further than the game");
        assertNull(biomes.withoutParticles(8, -200, 8));
        assertNotNull(biomes.withoutParticles(39, 39, -23));
        biomes.stop();
        assertNull(biomes.withoutParticles(8, 8, 8), "outside the game's own pass");
        assertTrue(sectionsRead > 0);
    }
}
