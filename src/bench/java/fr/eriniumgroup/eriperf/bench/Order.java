package fr.eriniumgroup.eriperf.bench;

import java.util.Random;

/** Ordre des demandes de chunks d'un rectangle. Sans dépendance au jeu, pour être testé seul. */
public final class Order {
    /** Rectangle de chunks, bornes incluses. */
    public record Rect(int x0, int z0, int x1, int z1) {
        public static Rect of(int x0, int z0, int length, int width) {
            return new Rect(x0, z0, x0 + length - 1, z0 + width - 1);
        }

        public int length() {
            return x1 - x0 + 1;
        }

        public int width() {
            return z1 - z0 + 1;
        }

        public int count() {
            return length() * width();
        }

        public boolean contains(int x, int z) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }
    }

    private Order() {}

    /** Même codage que {@code ChunkPos.asLong}. */
    public static long pack(int x, int z) {
        return (x & 0xFFFFFFFFL) | ((z & 0xFFFFFFFFL) << 32);
    }

    public static int x(long key) {
        return (int) key;
    }

    public static int z(long key) {
        return (int) (key >>> 32);
    }

    /**
     * Toutes les positions du rectangle : colonne par colonne (x puis z) sans graine,
     * mélangées de façon reproductible avec une graine.
     */
    public static long[] positions(Rect rect, Long seed) {
        long[] positions = new long[rect.count()];
        int i = 0;
        for (int x = rect.x0(); x <= rect.x1(); x++) {
            for (int z = rect.z0(); z <= rect.z1(); z++) {
                positions[i++] = pack(x, z);
            }
        }
        if (seed != null) {
            Random random = new Random(seed);
            for (int last = positions.length - 1; last > 0; last--) {
                int pick = random.nextInt(last + 1);
                long swap = positions[last];
                positions[last] = positions[pick];
                positions[pick] = swap;
            }
        }
        return positions;
    }
}
