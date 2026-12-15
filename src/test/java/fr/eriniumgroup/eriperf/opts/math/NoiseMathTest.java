package fr.eriniumgroup.eriperf.opts.math;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Random;

import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.junit.jupiter.api.Test;

/** Le jeu n'a pas ses Mixins dans les essais : ses classes servent de référence, au bit près. */
class NoiseMathTest {
    private static final int SAMPLES = 200_000;

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    /** Des valeurs ordinaires, entières, négatives et lointaines. */
    private static double coordinate(Random random) {
        return switch (random.nextInt(4)) {
            case 0 -> random.nextInt(2001) - 1000;
            case 1 -> (random.nextDouble() - 0.5) * 64;
            case 2 -> (random.nextDouble() - 0.5) * 60_000_000;
            default -> (random.nextDouble() - 0.5) * 100_000;
        };
    }

    private static void assertSameBits(double expected, double actual, Object context) {
        assertEquals(Double.doubleToLongBits(expected), Double.doubleToLongBits(actual), context::toString);
    }

    @Test
    void wrapIsTheGames() {
        Random random = new Random(1);
        for (int i = 0; i < SAMPLES; i++) {
            double value = coordinate(random) * (random.nextBoolean() ? 1 : 4096);
            assertSameBits(PerlinNoise.wrap(value), NoiseMath.wrap(value), value);
        }
    }

    /** Le jeu arrondit par un {@code long} qui sature : au-delà de 3e26 son résultat n'est plus celui de {@code Math.floor}. */
    @Test
    void wrapIsTheGamesForExtremeValues() {
        double[] values = {4e26, -4e26, 1e30, -1e30, Double.MAX_VALUE, -Double.MAX_VALUE, Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY, Double.NaN, -0.0, 0.0};
        for (double value : values) {
            assertSameBits(PerlinNoise.wrap(value), NoiseMath.wrap(value), value);
        }
    }

    @Test
    void improvedNoiseIsTheGames() throws ReflectiveOperationException {
        for (long seed : new long[] {0, 1, -77, 4815162342L}) {
            ImprovedNoise game = new ImprovedNoise(new LegacyRandomSource(seed));
            byte[] permutation = (byte[]) field(game, "p");
            Random random = new Random(seed);
            for (int i = 0; i < SAMPLES; i++) {
                double x = coordinate(random), y = coordinate(random), z = coordinate(random);
                // Sans étirement vertical la plupart du temps ; sinon avec une limite positive ou négative.
                double yScale = random.nextInt(3) == 0 ? random.nextDouble() * 8 : 0;
                double yMax = (random.nextDouble() - 0.3) * 4;
                double expected = game.noise(x, y, z, yScale, yMax);
                double actual = NoiseMath.noise(permutation, game.xo, game.yo, game.zo, x, y, z, yScale, yMax);
                assertSameBits(expected, actual, "seed " + seed + " " + x + " " + y + " " + z + " " + yScale);
            }
        }
    }

    @Test
    void perlinSumOfOctavesIsTheGames() throws ReflectiveOperationException {
        // Une octave absente (amplitude nulle) : le cas où le niveau vaut null.
        PerlinNoise game = PerlinNoise.create(new LegacyRandomSource(99), -6, 1.0, 1.5, 0.0, 0.25);
        ImprovedNoise[] levels = (ImprovedNoise[]) field(game, "noiseLevels");
        double[] amplitudes = ((it.unimi.dsi.fastutil.doubles.DoubleList) field(game, "amplitudes")).toDoubleArray();
        double inputFactor = (double) field(game, "lowestFreqInputFactor");
        double valueFactor = (double) field(game, "lowestFreqValueFactor");
        Random random = new Random(5);
        for (int i = 0; i < SAMPLES; i++) {
            double x = coordinate(random), y = coordinate(random), z = coordinate(random);
            assertSameBits(game.getValue(x, y, z),
                    NoiseMath.perlin(levels, amplitudes, inputFactor, valueFactor, x, y, z), x + " " + y + " " + z);
        }
    }
}
