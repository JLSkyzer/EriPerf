/*
 * Ported from C2ME (c2me-opts-worldgen-general), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.worldgen;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * {@link LegacyRandomSource} for one thread only: the same sequence, without the atomic update at every call.
 * It stays a {@code LegacyRandomSource}, so that {@code WorldgenRandom} and the code that tests the type treat it
 * as the game's own.
 */
public final class NonAtomicLegacyRandom extends LegacyRandomSource {
    private static final long MULTIPLIER = 25214903917L;
    private static final long INCREMENT = 11L;
    private static final long MASK = 281474976710655L;

    /** Set by {@link #setSeed}, which the superclass constructor calls: no initial value here. */
    private long state;

    public NonAtomicLegacyRandom(long seed) {
        super(seed);
    }

    /** What {@code LegacyPositionalRandomFactory.at} returns. */
    public static RandomSource at(long factorySeed, int x, int y, int z) {
        return new NonAtomicLegacyRandom(Mth.getSeed(x, y, z) ^ factorySeed);
    }

    /** What {@code LegacyPositionalRandomFactory.fromHashOf} returns. */
    public static RandomSource fromHashOf(long factorySeed, String name) {
        return new NonAtomicLegacyRandom((long) name.hashCode() ^ factorySeed);
    }

    @Override
    public RandomSource fork() {
        return new NonAtomicLegacyRandom(this.nextLong());
    }

    @Override
    public void setSeed(long seed) {
        // The superclass also forgets a pending Gaussian value.
        super.setSeed(seed);
        this.state = (seed ^ MULTIPLIER) & MASK;
    }

    @Override
    public int next(int bits) {
        long next = this.state * MULTIPLIER + INCREMENT & MASK;
        this.state = next;
        return (int) (next >> 48 - bits);
    }
}
