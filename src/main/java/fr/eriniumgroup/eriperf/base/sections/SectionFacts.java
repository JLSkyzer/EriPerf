package fr.eriniumgroup.eriperf.base.sections;

import java.util.function.Predicate;

/**
 * What the 16x16x16 blocks of a section can hold, worked out once and remembered until a block changes it. Lets the game
 * skip reading blocks one by one to learn that there is nothing there. "May hold" can be wrong in one direction only:
 * a block that was removed can still be announced, a block that is there always is.
 *
 * @param <S> the type of the blocks
 */
public final class SectionFacts<S> {
    /** What is asked about a block; the answer for a given block must never change. */
    public interface Traits<S> {
        boolean holdsFluid(S block);

        /** Whether its collision shape can reach outside its own position. */
        boolean isOversized(S block);

        boolean ticksRandomly(S block);
    }

    /** The section itself. */
    public interface Blocks<S> {
        /** True when a block that matches is there, or might be. */
        boolean eriperf$mayHold(Predicate<S> wanted);

        S eriperf$blockAt(int x, int y, int z);
    }

    private static final byte UNKNOWN = 0;
    private static final byte NO = 1;
    private static final byte MAYBE = 2;

    private final Traits<S> traits;
    private byte fluid;
    private byte oversized;
    /** One bit per position, set where the block ticks randomly; null until asked. */
    private long[] ticking;

    public SectionFacts(Traits<S> traits) {
        this.traits = traits;
    }

    public boolean mayHoldFluid(Blocks<S> section) {
        if (fluid == UNKNOWN) {
            fluid = section.eriperf$mayHold(traits::holdsFluid) ? MAYBE : NO;
        }
        return fluid == MAYBE;
    }

    public boolean mayHoldOversized(Blocks<S> section) {
        if (oversized == UNKNOWN) {
            oversized = section.eriperf$mayHold(traits::isOversized) ? MAYBE : NO;
        }
        return oversized == MAYBE;
    }

    /** Exact, unlike the two others. Coordinates from 0 to 15. */
    public boolean ticksRandomly(int x, int y, int z, Blocks<S> section) {
        long[] bits = ticking;
        if (bits == null) {
            bits = ticking = tickingBlocks(section);
        }
        int index = index(x, y, z);
        return (bits[index >> 6] >>> index & 1L) != 0;
    }

    private long[] tickingBlocks(Blocks<S> section) {
        long[] bits = new long[64];
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (traits.ticksRandomly(section.eriperf$blockAt(x, y, z))) {
                        int index = index(x, y, z);
                        bits[index >> 6] |= 1L << index;
                    }
                }
            }
        }
        return bits;
    }

    /** To call after a block was put in the section. */
    public void placed(int x, int y, int z, S block) {
        if (fluid == NO && traits.holdsFluid(block)) {
            fluid = MAYBE;
        }
        if (oversized == NO && traits.isOversized(block)) {
            oversized = MAYBE;
        }
        long[] bits = ticking;
        if (bits != null) {
            int index = index(x, y, z);
            if (traits.ticksRandomly(block)) {
                bits[index >> 6] |= 1L << index;
            } else {
                bits[index >> 6] &= ~(1L << index);
            }
        }
    }

    /** To call after the blocks were replaced as a whole. */
    public void forget() {
        fluid = UNKNOWN;
        oversized = UNKNOWN;
        ticking = null;
    }

    private static int index(int x, int y, int z) {
        return y << 8 | z << 4 | x;
    }
}
