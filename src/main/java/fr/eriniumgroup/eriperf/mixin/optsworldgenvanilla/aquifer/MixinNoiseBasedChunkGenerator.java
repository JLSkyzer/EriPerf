/*
 * Ported from C2ME (c2me-opts-worldgen-vanilla), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt. Rewritten against the game's own code (see docs/ecarts-c2me.md).
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.aquifer;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(NoiseBasedChunkGenerator.class)
public class MixinNoiseBasedChunkGenerator {
    /**
     * @author ishland
     * @reason the lowest level worth a test is worked out once
     */
    @Overwrite
    private static Aquifer.FluidPicker createFluidPicker(NoiseGeneratorSettings settings) {
        final Aquifer.FluidStatus lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        final int seaLevel = settings.seaLevel();
        final Aquifer.FluidStatus water = new Aquifer.FluidStatus(seaLevel, settings.defaultFluid());
        final int lavaBelow = Math.min(-54, seaLevel);
        return (x, y, z) -> y < lavaBelow ? lava : water;
    }
}
