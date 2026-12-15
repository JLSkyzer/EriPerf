/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.pooling;

import java.util.BitSet;

import fr.eriniumgroup.eriperf.opts.allocs.BitSetCache;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(OreFeature.class)
public class MixinOreFeature {
    /** The bits mark blocks of one vein, within one call of {@code doPlace}: nothing keeps them afterwards. */
    @Redirect(method = "doPlace", at = @At(value = "NEW", target = "java/util/BitSet"))
    private BitSet eriperf$cachedBitSet(int bits) {
        return BitSetCache.getCleared(bits);
    }
}
