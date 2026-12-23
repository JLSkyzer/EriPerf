/*
 * Ported from C2ME (c2me-base, c2me-threading-worldgen, MixinChunkStatus), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import java.util.function.IntUnaryOperator;

/**
 * How far around its chunk a generation step needs to be alone. The game's range says how far it reads; neighbours
 * that only need their structures and biomes are not written to.
 */
public final class LockRadius {
    private LockRadius() {
    }

    /**
     * @param range               how far the step reads
     * @param distance            distance from a full chunk at which the game asks for this step
     * @param statusIndexAtDistance the step the game asks of a chunk at a given distance from a full one
     */
    public static int reduced(int range, int distance, IntUnaryOperator statusIndexAtDistance, int biomesIndex) {
        for (int i = 0; i <= range; i++) {
            if (statusIndexAtDistance.applyAsInt(distance + i) <= biomesIndex) {
                return Math.min(range, Math.max(0, i - 1));
            }
        }
        return range;
    }
}
