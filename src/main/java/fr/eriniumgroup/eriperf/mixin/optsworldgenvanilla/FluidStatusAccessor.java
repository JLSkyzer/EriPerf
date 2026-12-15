/*
 * Ported from C2ME (c2me-opts-worldgen-vanilla), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt. Rewritten against the game's own code (see docs/ecarts-c2me.md).
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla;

import net.minecraft.world.level.levelgen.Aquifer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Aquifer.FluidStatus.class)
public interface FluidStatusAccessor {
    @Accessor("fluidLevel")
    int eriperf$fluidLevel();
}
