package fr.eriniumgroup.eriperf.optsworldgenvanilla;

/**
 * The preliminary surface heights of one dimension, shared by the chunks being generated. The game keeps them for one
 * chunk only, and each chunk asks for those of its neighbours, several chunks away. A height depends on the column and
 * the dimension's noise alone, except where the terrain blends with an older one, which does not use this.
 *
 * <p>One {@code long} per slot holds the column and its height together, so threads read and write without locking:
 * the worst a race does is compute a height again.
 */
public final class SurfaceHeights {
    /** No height is stored for the column. */
    public static final int MISSING = Integer.MIN_VALUE;

    private static final int SIZE_BITS = 16;
    private static final int COORDINATE_BITS = 24;
    private static final long COORDINATE_MASK = (1L << COORDINATE_BITS) - 1;
    private static final long PRESENT = 1L << 63;
    /** Stands for the game's {@link Integer#MAX_VALUE}, no ground found; no dimension reaches it. */
    private static final int NONE = 0x3FFF;

    private final long[] slots = new long[1 << SIZE_BITS];
    private final int minY;
    private final int height;
    private final int cellHeight;

    public SurfaceHeights(int minY, int height, int cellHeight) {
        this.minY = minY;
        this.height = height;
        this.cellHeight = cellHeight;
    }

    /** Whether a chunk that goes down the column this way finds the same heights. */
    public boolean matches(int minY, int height, int cellHeight) {
        return this.minY == minY && this.height == height && this.cellHeight == cellHeight;
    }

    /** @param column the game's packed column, in blocks, both coordinates multiples of four */
    public int get(long column) {
        long slot = this.slots[slot(column)];
        if ((slot & ~0x7FFFL) != key(column)) {
            return MISSING;
        }
        // Fifteen bits, signed.
        int value = (int) (slot << 49 >> 49);
        return value == NONE ? Integer.MAX_VALUE : value;
    }

    public void put(long column, int value) {
        int stored = value == Integer.MAX_VALUE ? NONE : value;
        this.slots[slot(column)] = key(column) | stored & 0x7FFF;
    }

    private static long key(long column) {
        long x = ((int) column >> 2) & COORDINATE_MASK;
        long z = ((int) (column >>> 32) >> 2) & COORDINATE_MASK;
        return PRESENT | x << (15 + COORDINATE_BITS) | z << 15;
    }

    private static int slot(long column) {
        return (int) (column * 0x9E3779B97F4A7C15L >>> (64 - SIZE_BITS));
    }
}
