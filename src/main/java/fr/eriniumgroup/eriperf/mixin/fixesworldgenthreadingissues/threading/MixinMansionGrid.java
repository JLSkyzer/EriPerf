/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import fr.eriniumgroup.eriperf.fixes.worldgen.ConcurrentFlagMatrix;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces$MansionGrid")
public class MixinMansionGrid {
    @Redirect(method = "<init>", at = @At(value = "NEW",
            target = "net/minecraft/world/level/levelgen/structure/structures/WoodlandMansionPieces$SimpleGrid"), require = 5)
    private WoodlandMansionPieces.SimpleGrid eriperf$newGrid(int width, int height, int valueIfOutside) {
        return new ConcurrentFlagMatrix(width, height, valueIfOutside);
    }
}
