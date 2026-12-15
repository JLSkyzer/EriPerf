/*
 * Ported from C2ME (c2me-opts-worldgen-general), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgengeneral;

import fr.eriniumgroup.eriperf.opts.worldgen.NonAtomicLegacyRandom;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.feature.GeodeFeature;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({NoiseBasedChunkGenerator.class, GeodeFeature.class, ChunkGenerator.class,
        RandomSpreadStructurePlacement.class})
public class MixinRedirectLegacyRandom {
    @Redirect(method = "*", at = @At(value = "NEW", target = "net/minecraft/world/level/levelgen/LegacyRandomSource"))
    private LegacyRandomSource eriperf$nonAtomic(long seed) {
        return new NonAtomicLegacyRandom(seed);
    }
}
