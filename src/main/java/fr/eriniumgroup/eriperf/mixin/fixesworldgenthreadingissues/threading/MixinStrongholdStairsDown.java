/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import fr.eriniumgroup.eriperf.fixes.worldgen.StrongholdThreadLocals;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(StrongholdPieces.StairsDown.class)
public class MixinStrongholdStairsDown {
    @Redirect(method = "addChildren", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/structure/structures/StrongholdPieces;imposedPiece:Ljava/lang/Class;",
            opcode = Opcodes.PUTSTATIC))
    private void eriperf$setImposedPiece(Class<? extends StrongholdPieces.StrongholdPiece> value) {
        StrongholdThreadLocals.IMPOSED_PIECE.set(value);
    }
}
