package fr.eriniumgroup.eriperf.optsworldgenvanilla;

import java.util.Arrays;

/**
 * Which horizontal layers of an aquifer's cells all hold the same fluid level. Between cells of one level the game finds
 * no pressure, so a block above that level with only such cells around it is empty whichever of them is nearest.
 * Each layer is looked at once. Not thread safe, like the aquifer it belongs to.
 */
public final class UniformLayers {
    @FunctionalInterface
    public interface LevelOfCell {
        int level(int cell, int gridY);
    }

    private static final long UNKNOWN = Long.MAX_VALUE;
    private static final long MIXED = Long.MIN_VALUE;

    private final int minGridY;
    private final int cellsPerLayer;
    private final LevelOfCell levels;
    private final long[] layers;

    public UniformLayers(int minGridY, int layers, int cellsPerLayer, LevelOfCell levels) {
        this.minGridY = minGridY;
        this.cellsPerLayer = cellsPerLayer;
        this.levels = levels;
        this.layers = new long[layers];
        Arrays.fill(this.layers, UNKNOWN);
    }

    /** Whether the layers {@code gridY - 1} to {@code gridY + 1} share one level, at or below {@code blockY}. */
    public boolean emptyAround(int gridY, int blockY) {
        final int layer = gridY - this.minGridY;
        if (layer < 1 || layer + 1 >= this.layers.length) {
            return false;
        }
        final long level = this.levelOfLayer(layer);
        return level != MIXED && level <= blockY
                && level == this.levelOfLayer(layer - 1) && level == this.levelOfLayer(layer + 1);
    }

    private long levelOfLayer(int layer) {
        long level = this.layers[layer];
        if (level == UNKNOWN) {
            level = this.levels.level(0, layer + this.minGridY);
            for (int cell = 1; cell < this.cellsPerLayer; cell++) {
                if (this.levels.level(cell, layer + this.minGridY) != level) {
                    level = MIXED;
                    break;
                }
            }
            this.layers[layer] = level;
        }
        return level;
    }
}
