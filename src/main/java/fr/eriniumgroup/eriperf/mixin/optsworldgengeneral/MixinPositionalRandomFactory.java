/*
 * Ported from C2ME (c2me-opts-worldgen-general), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgengeneral;

import fr.eriniumgroup.eriperf.opts.worldgen.NonAtomicLegacyRandom;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LegacyRandomSource.LegacyPositionalRandomFactory.class)
public abstract class MixinPositionalRandomFactory {
    @Shadow
    @Final
    private long seed;

    /**
     * @author ishland
     * @reason non-atomic
     */
    @Overwrite
    public RandomSource at(int x, int y, int z) {
        return NonAtomicLegacyRandom.at(this.seed, x, y, z);
    }

    /**
     * @author ishland
     * @reason non-atomic
     */
    @Overwrite
    public RandomSource fromHashOf(String name) {
        return NonAtomicLegacyRandom.fromHashOf(this.seed, name);
    }
}
