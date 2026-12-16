/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.feature.stateproviders.RandomizedIntStateProvider;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The provider looks its property up the first time it is asked: the write is made under the provider's lock. */
@Mixin(RandomizedIntStateProvider.class)
public class MixinRandomizedIntStateProvider {
    @Shadow
    private IntegerProperty property;

    @Redirect(method = "getState", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/feature/stateproviders/RandomizedIntStateProvider;property:Lnet/minecraft/world/level/block/state/properties/IntegerProperty;",
            opcode = Opcodes.PUTFIELD))
    private void eriperf$setProperty(RandomizedIntStateProvider provider, IntegerProperty value) {
        if (this.property != null) {
            System.err.println("Detected different property settings in RandomizedIntStateProvider! Expected "
                    + this.property + " but got " + value);
        }
        synchronized (this) {
            this.property = value;
        }
    }
}
