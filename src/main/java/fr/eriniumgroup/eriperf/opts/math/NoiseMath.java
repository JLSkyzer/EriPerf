/*
 * Ported from C2ME (c2me-opts-math), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.math;

import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

/**
 * Le bruit du jeu avec moins de conversions de types. Chaque résultat est identique au bit près à celui du jeu
 * (essai {@code NoiseMathTest}).
 */
public final class NoiseMath {
    /** Les gradients de {@code SimplexNoise}, à plat : quatre cases par gradient, la dernière inutilisée. */
    private static final double[] GRADIENT = {
            1, 1, 0, 0, -1, 1, 0, 0, 1, -1, 0, 0, -1, -1, 0, 0,
            1, 0, 1, 0, -1, 0, 1, 0, 1, 0, -1, 0, -1, 0, -1, 0,
            0, 1, 1, 0, 0, -1, 1, 0, 0, 1, -1, 0, 0, -1, -1, 0,
            1, 1, 0, 0, 0, -1, 1, 0, -1, 1, 0, 0, 0, -1, -1, 0,
    };

    private NoiseMath() {
    }

    /** {@code PerlinNoise.wrap}, with the game's rounding through a {@code long} (it saturates for huge values). */
    public static double wrap(double value) {
        return value - (double) Mth.lfloor(value / 3.3554432E7 + 0.5) * 3.3554432E7;
    }

    /** {@code ImprovedNoise.noise(x, y, z, yScale, yMax)}. */
    public static double noise(byte[] permutation, double xo, double yo, double zo,
                               double x, double y, double z, double yScale, double yMax) {
        double shiftedX = x + xo;
        double shiftedY = y + yo;
        double shiftedZ = z + zo;
        int cellX = Mth.floor(shiftedX);
        int cellY = Mth.floor(shiftedY);
        int cellZ = Mth.floor(shiftedZ);
        double localX = shiftedX - cellX;
        double localY = shiftedY - cellY;
        double localZ = shiftedZ - cellZ;
        double snap = 0.0;
        if (yScale != 0.0) {
            double limited = yMax >= 0.0 && yMax < localY ? yMax : localY;
            snap = Mth.floor(limited / yScale + 1.0E-7F) * yScale;
        }
        return sampleAndLerp(permutation, cellX, cellY, cellZ, localX, localY - snap, localZ, localY);
    }

    /** {@code ImprovedNoise.sampleAndLerp} : les huit coins de la cellule et leur interpolation, sans appel. */
    public static double sampleAndLerp(byte[] p, int cellX, int cellY, int cellZ,
                                       double x, double y, double z, double fadeY) {
        final int px0 = p[cellX & 0xFF] & 0xFF;
        final int px1 = p[(cellX + 1) & 0xFF] & 0xFF;
        final int p00 = p[(px0 + cellY) & 0xFF] & 0xFF;
        final int p10 = p[(px1 + cellY) & 0xFF] & 0xFF;
        final int p01 = p[(px0 + cellY + 1) & 0xFF] & 0xFF;
        final int p11 = p[(px1 + cellY + 1) & 0xFF] & 0xFF;

        final int g000 = (p[(p00 + cellZ) & 0xFF] & 15) << 2;
        final int g100 = (p[(p10 + cellZ) & 0xFF] & 15) << 2;
        final int g010 = (p[(p01 + cellZ) & 0xFF] & 15) << 2;
        final int g110 = (p[(p11 + cellZ) & 0xFF] & 15) << 2;
        final int g001 = (p[(p00 + cellZ + 1) & 0xFF] & 15) << 2;
        final int g101 = (p[(p10 + cellZ + 1) & 0xFF] & 15) << 2;
        final int g011 = (p[(p01 + cellZ + 1) & 0xFF] & 15) << 2;
        final int g111 = (p[(p11 + cellZ + 1) & 0xFF] & 15) << 2;

        final double x1 = x - 1.0;
        final double y1 = y - 1.0;
        final double z1 = z - 1.0;
        final double v000 = GRADIENT[g000] * x + GRADIENT[g000 | 1] * y + GRADIENT[g000 | 2] * z;
        final double v100 = GRADIENT[g100] * x1 + GRADIENT[g100 | 1] * y + GRADIENT[g100 | 2] * z;
        final double v010 = GRADIENT[g010] * x + GRADIENT[g010 | 1] * y1 + GRADIENT[g010 | 2] * z;
        final double v110 = GRADIENT[g110] * x1 + GRADIENT[g110 | 1] * y1 + GRADIENT[g110 | 2] * z;
        final double v001 = GRADIENT[g001] * x + GRADIENT[g001 | 1] * y + GRADIENT[g001 | 2] * z1;
        final double v101 = GRADIENT[g101] * x1 + GRADIENT[g101 | 1] * y + GRADIENT[g101 | 2] * z1;
        final double v011 = GRADIENT[g011] * x + GRADIENT[g011 | 1] * y1 + GRADIENT[g011 | 2] * z1;
        final double v111 = GRADIENT[g111] * x1 + GRADIENT[g111 | 1] * y1 + GRADIENT[g111 | 2] * z1;

        final double fx = x * x * x * (x * (x * 6.0 - 15.0) + 10.0);
        final double fy = fadeY * fadeY * fadeY * (fadeY * (fadeY * 6.0 - 15.0) + 10.0);
        final double fz = z * z * z * (z * (z * 6.0 - 15.0) + 10.0);

        final double near00 = v000 + fx * (v100 - v000);
        final double near10 = v010 + fx * (v110 - v010);
        final double far00 = v001 + fx * (v101 - v001);
        final double far10 = v011 + fx * (v111 - v011);
        final double near = near00 + fy * (near10 - near00);
        final double far = far00 + fy * (far10 - far00);
        return near + fz * (far - near);
    }

    /** {@code PerlinNoise.getValue(x, y, z)} : la somme des octaves, les amplitudes lues dans un tableau. */
    public static double perlin(ImprovedNoise[] levels, double[] amplitudes, double inputFactor, double valueFactor,
                                double x, double y, double z) {
        double sum = 0.0;
        double input = inputFactor;
        double weight = valueFactor;
        for (int i = 0; i < levels.length; i++) {
            ImprovedNoise level = levels[i];
            if (level != null) {
                @SuppressWarnings("deprecation")
                double value = level.noise(wrap(x * input), wrap(y * input), wrap(z * input), 0.0, 0.0);
                sum += amplitudes[i] * value * weight;
            }
            input *= 2.0;
            weight /= 2.0;
        }
        return sum;
    }
}
