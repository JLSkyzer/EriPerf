/*
 * Ported from C2ME (c2me-opts-worldgen-vanilla), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt. Rewritten against the game's own code (see docs/ecarts-c2me.md).
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.aquifer;

import javax.annotation.Nullable;

import fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.FluidStatusAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * {@code computeSubstance} of the game's aquifer, without the {@code MutableDouble} (and the boxed {@code Double}
 * read back at every pressure). Every comparison, product and call happens in the game's order: the result is the
 * same.
 * {@code computeFluid} is deliberately left to the game (C2ME's copy drops its deep dark test).
 */
@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class MixinNoiseBasedAquifer {
    @Shadow
    @Final
    private static double FLOWING_UPDATE_SIMULARITY;
    @Shadow
    @Final
    private PositionalRandomFactory positionalRandomFactory;
    @Shadow
    @Final
    protected long[] aquiferLocationCache;
    @Shadow
    @Final
    private Aquifer.FluidPicker globalFluidPicker;
    @Shadow
    @Final
    protected DensityFunction barrierNoise;
    @Shadow
    protected boolean shouldScheduleFluidUpdate;

    @Shadow
    protected abstract int getIndex(int gridX, int gridY, int gridZ);

    @Shadow
    protected abstract Aquifer.FluidStatus getAquiferStatus(long packedPos);

    /** The barrier noise at the position being computed; NaN until needed (the game's {@code MutableDouble}). */
    @Unique
    private double eriperf$barrier;

    /**
     * @author ishland
     * @reason fewer allocations and lookups, same results
     */
    @Nullable
    @Overwrite
    public BlockState computeSubstance(DensityFunction.FunctionContext context, double density) {
        final int blockX = context.blockX();
        final int blockY = context.blockY();
        final int blockZ = context.blockZ();
        if (density > 0.0) {
            this.shouldScheduleFluidUpdate = false;
            return null;
        }
        if (this.globalFluidPicker.computeFluid(blockX, blockY, blockZ).at(blockY).is(Blocks.LAVA)) {
            this.shouldScheduleFluidUpdate = false;
            return Blocks.LAVA.defaultBlockState();
        }

        final int gridX = Math.floorDiv(blockX - 5, 16);
        final int gridY = Math.floorDiv(blockY + 1, 12);
        final int gridZ = Math.floorDiv(blockZ - 5, 16);
        int nearest = Integer.MAX_VALUE;
        int second = Integer.MAX_VALUE;
        int third = Integer.MAX_VALUE;
        long nearestPos = 0L;
        long secondPos = 0L;
        long thirdPos = 0L;
        for (int dx = 0; dx <= 1; ++dx) {
            for (int dy = -1; dy <= 1; ++dy) {
                for (int dz = 0; dz <= 1; ++dz) {
                    final int cellX = gridX + dx;
                    final int cellY = gridY + dy;
                    final int cellZ = gridZ + dz;
                    final int index = this.getIndex(cellX, cellY, cellZ);
                    long packed = this.aquiferLocationCache[index];
                    if (packed == Long.MAX_VALUE) {
                        final RandomSource random = this.positionalRandomFactory.at(cellX, cellY, cellZ);
                        packed = BlockPos.asLong(cellX * 16 + random.nextInt(10), cellY * 12 + random.nextInt(9),
                                cellZ * 16 + random.nextInt(10));
                        this.aquiferLocationCache[index] = packed;
                    }
                    final int offsetX = BlockPos.getX(packed) - blockX;
                    final int offsetY = BlockPos.getY(packed) - blockY;
                    final int offsetZ = BlockPos.getZ(packed) - blockZ;
                    final int distance = offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ;
                    if (nearest >= distance) {
                        thirdPos = secondPos;
                        secondPos = nearestPos;
                        nearestPos = packed;
                        third = second;
                        second = nearest;
                        nearest = distance;
                    } else if (second >= distance) {
                        thirdPos = secondPos;
                        secondPos = packed;
                        third = second;
                        second = distance;
                    } else if (third >= distance) {
                        thirdPos = packed;
                        third = distance;
                    }
                }
            }
        }

        final Aquifer.FluidStatus status = this.getAquiferStatus(nearestPos);
        final double nearness = eriperf$similarity(nearest, second);
        final BlockState state = status.at(blockY);
        if (nearness <= 0.0) {
            this.shouldScheduleFluidUpdate = nearness >= FLOWING_UPDATE_SIMULARITY;
            return state;
        }
        if (state.is(Blocks.WATER)
                && this.globalFluidPicker.computeFluid(blockX, blockY - 1, blockZ).at(blockY - 1).is(Blocks.LAVA)) {
            this.shouldScheduleFluidUpdate = true;
            return state;
        }

        this.eriperf$barrier = Double.NaN;
        final Aquifer.FluidStatus secondStatus = this.getAquiferStatus(secondPos);
        final double pressure = nearness * this.eriperf$pressure(context, status, secondStatus);
        if (density + pressure > 0.0) {
            this.shouldScheduleFluidUpdate = false;
            return null;
        }
        final Aquifer.FluidStatus thirdStatus = this.getAquiferStatus(thirdPos);
        final double nearnessToThird = eriperf$similarity(nearest, third);
        if (nearnessToThird > 0.0) {
            final double pressureToThird = nearness * nearnessToThird
                    * this.eriperf$pressure(context, status, thirdStatus);
            if (density + pressureToThird > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return null;
            }
        }
        final double secondNearnessToThird = eriperf$similarity(second, third);
        if (secondNearnessToThird > 0.0) {
            final double pressureBetween = nearness * secondNearnessToThird
                    * this.eriperf$pressure(context, secondStatus, thirdStatus);
            if (density + pressureBetween > 0.0) {
                this.shouldScheduleFluidUpdate = false;
                return null;
            }
        }
        this.shouldScheduleFluidUpdate = true;
        return state;
    }

    /** {@code Aquifer.NoiseBasedAquifer.similarity}. */
    @Unique
    private static double eriperf$similarity(int first, int second) {
        return 1.0 - (double) Math.abs(second - first) / 25.0;
    }

    /** {@code Aquifer.NoiseBasedAquifer.calculatePressure}, the barrier noise kept in a field. */
    @Unique
    private double eriperf$pressure(DensityFunction.FunctionContext context, Aquifer.FluidStatus first,
                                    Aquifer.FluidStatus second) {
        final int blockY = context.blockY();
        final BlockState firstState = first.at(blockY);
        final BlockState secondState = second.at(blockY);
        if (firstState.is(Blocks.LAVA) && secondState.is(Blocks.WATER)
                || firstState.is(Blocks.WATER) && secondState.is(Blocks.LAVA)) {
            return 2.0;
        }
        final int firstLevel = ((FluidStatusAccessor) (Object) first).eriperf$fluidLevel();
        final int secondLevel = ((FluidStatusAccessor) (Object) second).eriperf$fluidLevel();
        final int levelGap = Math.abs(firstLevel - secondLevel);
        if (levelGap == 0) {
            return 0.0;
        }
        final double middle = 0.5 * (double) (firstLevel + secondLevel);
        final double offset = (double) blockY + 0.5 - middle;
        final double margin = (double) levelGap / 2.0 - Math.abs(offset);
        final double shaped;
        if (offset > 0.0) {
            final double above = 0.0 + margin;
            shaped = above > 0.0 ? above / 1.5 : above / 2.5;
        } else {
            final double below = 3.0 + margin;
            shaped = below > 0.0 ? below / 3.0 : below / 10.0;
        }
        final double barrier;
        if (!(shaped < -2.0) && !(shaped > 2.0)) {
            if (Double.isNaN(this.eriperf$barrier)) {
                this.eriperf$barrier = this.barrierNoise.compute(context);
            }
            barrier = this.eriperf$barrier;
        } else {
            barrier = 0.0;
        }
        return 2.0 * (barrier + shaped);
    }
}
