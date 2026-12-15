package fr.eriniumgroup.eriperf.opts.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Random;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.junit.jupiter.api.Test;

/** Le générateur du jeu sert de référence : les deux reçoivent la même suite d'appels. */
class NonAtomicLegacyRandomTest {
    private static void assertSameCalls(RandomSource game, RandomSource mine, long plan, int calls) {
        Random choice = new Random(plan);
        for (int i = 0; i < calls; i++) {
            String step = "plan " + plan + " appel " + i;
            switch (choice.nextInt(9)) {
                case 0 -> assertEquals(game.nextInt(), mine.nextInt(), step);
                case 1 -> {
                    int bound = 1 + choice.nextInt(1000);
                    assertEquals(game.nextInt(bound), mine.nextInt(bound), step);
                }
                case 2 -> assertEquals(game.nextLong(), mine.nextLong(), step);
                case 3 -> assertEquals(game.nextBoolean(), mine.nextBoolean(), step);
                case 4 -> assertEquals(game.nextFloat(), mine.nextFloat(), step);
                case 5 -> assertEquals(game.nextDouble(), mine.nextDouble(), step);
                case 6 -> assertEquals(game.nextGaussian(), mine.nextGaussian(), step);
                case 7 -> {
                    long seed = choice.nextLong();
                    game.setSeed(seed);
                    mine.setSeed(seed);
                }
                default -> {
                    game.consumeCount(3);
                    mine.consumeCount(3);
                }
            }
        }
    }

    @Test
    void sameSequencesAsTheGamesGenerator() {
        for (long seed : new long[] {0, 1, -1, Long.MIN_VALUE, 4815162342L}) {
            assertSameCalls(new LegacyRandomSource(seed), new NonAtomicLegacyRandom(seed), seed, 20_000);
        }
    }

    @Test
    void forksContinueTheSameSequences() {
        RandomSource game = new LegacyRandomSource(7);
        RandomSource mine = new NonAtomicLegacyRandom(7);
        assertSameCalls(game.fork(), mine.fork(), 1, 1000);
        assertSameCalls(game.forkPositional().at(10, -3, 8), mine.forkPositional().at(10, -3, 8), 2, 1000);
        assertSameCalls(game, mine, 3, 1000);
    }

    /** {@code WorldgenRandom} traite à part un {@code LegacyRandomSource} : ce traitement doit rester le même. */
    @Test
    void sameValuesWhenWrappedForWorldgen() {
        for (long seed : new long[] {3, -9000}) {
            assertSameCalls(new WorldgenRandom(new LegacyRandomSource(seed)),
                    new WorldgenRandom(new NonAtomicLegacyRandom(seed)), seed, 5000);
        }
    }

    @Test
    void positionalFactoryGivesTheGamesGenerators() {
        PositionalRandomFactory game = new LegacyRandomSource(1234).forkPositional();
        long factorySeed = new LegacyRandomSource(1234).nextLong();
        for (int i = 0; i < 200; i++) {
            int x = i * 31 - 3000;
            int y = i - 64;
            int z = -i * 17;
            assertSameCalls(game.at(x, y, z), NonAtomicLegacyRandom.at(factorySeed, x, y, z), i, 50);
            String name = "minecraft:noise_" + i;
            assertSameCalls(game.fromHashOf(name), NonAtomicLegacyRandom.fromHashOf(factorySeed, name), i, 50);
        }
        assertInstanceOf(LegacyRandomSource.class, NonAtomicLegacyRandom.at(factorySeed, 1, 2, 3));
    }
}
