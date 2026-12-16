/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import fr.eriniumgroup.eriperf.fixes.worldgen.PieceCount;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** How many of a piece were placed is counted per thread (see {@code MixinNetherPieceWeight}). */
@Mixin(NetherFortressPieces.NetherBridgePiece.class)
public class MixinNetherBridgePiece {
    private static final String W = "Lnet/minecraft/world/level/levelgen/structure/structures/NetherFortressPieces$PieceWeight;";

    @Redirect(method = {"updatePieceWeight", "generatePiece"}, at = @At(value = "FIELD", target = W + "placeCount:I", opcode = Opcodes.GETFIELD))
    private int eriperf$getPlaceCount(NetherFortressPieces.PieceWeight weight) {
        return ((PieceCount) weight).eriperf$placeCountOfThread().get();
    }

    @Redirect(method = "generatePiece", at = @At(value = "FIELD", target = W + "placeCount:I", opcode = Opcodes.PUTFIELD))
    private void eriperf$setPlaceCount(NetherFortressPieces.PieceWeight weight, int value) {
        ((PieceCount) weight).eriperf$placeCountOfThread().set(value);
    }
}
