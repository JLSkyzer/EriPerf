package fr.eriniumgroup.eriperf.base.sections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/** The blocks are letters here: w holds a fluid, L is larger than a block, g ticks randomly. */
class SectionFactsTest {
    private static final SectionFacts.Traits<Character> TRAITS = new SectionFacts.Traits<>() {
        @Override
        public boolean holdsFluid(Character block) {
            return block == 'w';
        }

        @Override
        public boolean isOversized(Character block) {
            return block == 'L';
        }

        @Override
        public boolean ticksRandomly(Character block) {
            return block == 'g';
        }
    };

    private static final class Section implements SectionFacts.Blocks<Character> {
        final SectionFacts<Character> facts = new SectionFacts<>(TRAITS);
        final char[] blocks = new char[4096];
        int scans;

        Section() {
            Arrays.fill(blocks, ' ');
        }

        void set(int x, int y, int z, char block) {
            blocks[y << 8 | z << 4 | x] = block;
            facts.placed(x, y, z, block);
        }

        @Override
        public boolean eriperf$mayHold(Predicate<Character> wanted) {
            scans++;
            for (char block : blocks) {
                if (wanted.test(block)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Character eriperf$blockAt(int x, int y, int z) {
            return blocks[y << 8 | z << 4 | x];
        }
    }

    @Test
    void aSectionWithoutFluidIsLookedAtOnce() {
        Section section = new Section();

        for (int i = 0; i < 5; i++) {
            assertFalse(section.facts.mayHoldFluid(section));
            assertFalse(section.facts.mayHoldOversized(section));
        }
        assertEquals(2, section.scans);
    }

    @Test
    void aFluidPlacedAfterTheAnswerIsSeen() {
        Section section = new Section();
        assertFalse(section.facts.mayHoldFluid(section));

        section.set(1, 2, 3, 's');
        assertFalse(section.facts.mayHoldFluid(section));
        section.set(1, 2, 3, 'w');

        assertTrue(section.facts.mayHoldFluid(section));
        assertFalse(section.facts.mayHoldOversized(section));
    }

    @Test
    void anOversizedBlockPlacedAfterTheAnswerIsSeen() {
        Section section = new Section();
        assertFalse(section.facts.mayHoldOversized(section));

        section.set(15, 15, 15, 'L');

        assertTrue(section.facts.mayHoldOversized(section));
    }

    @Test
    void contentsReplacedAsAWholeAreLookedAtAgain() {
        Section section = new Section();
        assertFalse(section.facts.mayHoldFluid(section));
        assertFalse(section.facts.ticksRandomly(0, 0, 0, section));

        section.blocks[0] = 'w';
        section.blocks[1] = 'g';
        section.facts.forget();

        assertTrue(section.facts.mayHoldFluid(section));
        assertTrue(section.facts.ticksRandomly(1, 0, 0, section));
    }

    @Test
    void everyPositionSaysWhetherItsBlockTicksWhateverWasPlacedAndRemoved() {
        Random random = new Random(7);
        Section section = new Section();
        for (int i = 0; i < 4096; i++) {
            section.blocks[i] = "gs w".charAt(random.nextInt(4));
        }
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 4096; i++) {
                int x = i & 15, z = i >> 4 & 15, y = i >> 8;
                assertEquals(section.blocks[i] == 'g', section.facts.ticksRandomly(x, y, z, section), "at " + i);
            }
            for (int i = 0; i < 2000; i++) {
                section.set(random.nextInt(16), random.nextInt(16), random.nextInt(16), "gs w".charAt(random.nextInt(4)));
            }
        }
    }
}
