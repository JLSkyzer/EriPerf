package fr.eriniumgroup.eriperf.fixes.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces.SimpleGrid;
import org.junit.jupiter.api.Test;

class ConcurrentFlagMatrixTest {
    private static final int SIZE = 12;

    @Test
    void behavesLikeTheGamesGridOnASingleThread() {
        SimpleGrid reference = new SimpleGrid(SIZE, SIZE, -1);
        SimpleGrid safe = new ConcurrentFlagMatrix(SIZE, SIZE, -1);
        Random random = new Random(5);
        for (int step = 0; step < 400; step++) {
            int x = random.nextInt(SIZE + 4) - 2;
            int y = random.nextInt(SIZE + 4) - 2;
            int value = random.nextInt(6);
            switch (random.nextInt(3)) {
                case 0 -> {
                    reference.set(x, y, value);
                    safe.set(x, y, value);
                }
                case 1 -> {
                    int x1 = x + random.nextInt(4);
                    int y1 = y + random.nextInt(4);
                    reference.set(x, y, x1, y1, value);
                    safe.set(x, y, x1, y1, value);
                }
                default -> {
                    int expected = random.nextInt(6);
                    reference.setif(x, y, expected, value);
                    safe.setif(x, y, expected, value);
                }
            }
        }
        for (int x = -2; x < SIZE + 2; x++) {
            for (int y = -2; y < SIZE + 2; y++) {
                assertEquals(reference.get(x, y), safe.get(x, y), "get " + x + "," + y);
                for (int v = 0; v < 6; v++) {
                    assertEquals(reference.edgesTo(x, y, v), safe.edgesTo(x, y, v), "edgesTo " + x + "," + y + "," + v);
                }
            }
        }
    }

    @Test
    void keepsEveryWriteOfSeveralThreads() throws Exception {
        SimpleGrid safe = new ConcurrentFlagMatrix(SIZE, SIZE, 0);
        List<Thread> threads = new ArrayList<>();
        for (int column = 0; column < SIZE; column++) {
            int x = column;
            Thread t = new Thread(() -> {
                for (int round = 1; round <= 200; round++) {
                    for (int y = 0; y < SIZE; y++) {
                        safe.set(x, y, round);
                        safe.edgesTo(x, y, round);
                    }
                }
            });
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) {
            t.join();
        }
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                assertEquals(200, safe.get(x, y));
            }
        }
    }
}
