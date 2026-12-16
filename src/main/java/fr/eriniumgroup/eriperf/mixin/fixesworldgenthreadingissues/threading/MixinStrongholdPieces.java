/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import fr.eriniumgroup.eriperf.fixes.worldgen.PieceCount;
import fr.eriniumgroup.eriperf.fixes.worldgen.StrongholdThreadLocals;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * What the game keeps in static fields while it lays out one stronghold (the pieces still to place, their total weight,
 * the piece the next one must be) is kept per thread, so that two strongholds can be laid out together.
 */
@Mixin(StrongholdPieces.class)
public class MixinStrongholdPieces {
    private static final String S = "Lnet/minecraft/world/level/levelgen/structure/structures/StrongholdPieces;";
    private static final String W = "Lnet/minecraft/world/level/levelgen/structure/structures/StrongholdPieces$PieceWeight;";

    @Redirect(method = "resetPieces", at = @At(value = "FIELD", target = S + "currentPieces:Ljava/util/List;", opcode = Opcodes.PUTSTATIC))
    private static void eriperf$setCurrentPieces(List<StrongholdPieces.PieceWeight> value) {
        StrongholdThreadLocals.CURRENT_PIECES.set(value);
    }

    @Redirect(method = {"resetPieces", "updatePieceWeight", "generatePieceFromSmallDoor"}, at = @At(value = "FIELD",
            target = S + "currentPieces:Ljava/util/List;", opcode = Opcodes.GETSTATIC), require = 4)
    private static List<StrongholdPieces.PieceWeight> eriperf$getCurrentPieces() {
        return StrongholdThreadLocals.CURRENT_PIECES.get();
    }

    @Redirect(method = {"updatePieceWeight", "generatePieceFromSmallDoor"}, at = @At(value = "FIELD",
            target = W + "placeCount:I", opcode = Opcodes.GETFIELD), require = 2)
    private static int eriperf$getPlaceCount(StrongholdPieces.PieceWeight weight) {
        return ((PieceCount) weight).eriperf$placeCountOfThread().get();
    }

    @Redirect(method = {"resetPieces", "generatePieceFromSmallDoor"}, at = @At(value = "FIELD",
            target = W + "placeCount:I", opcode = Opcodes.PUTFIELD), require = 2)
    private static void eriperf$setPlaceCount(StrongholdPieces.PieceWeight weight, int value) {
        ThreadLocal<Integer> count = ((PieceCount) weight).eriperf$placeCountOfThread();
        if (value == 0) {
            count.remove();
        } else {
            count.set(value);
        }
    }

    @Redirect(method = "updatePieceWeight", at = @At(value = "FIELD", target = S + "totalWeight:I", opcode = Opcodes.PUTSTATIC), require = 2)
    private static void eriperf$setTotalWeight(int value) {
        StrongholdThreadLocals.TOTAL_WEIGHT.set(value);
    }

    @Redirect(method = {"updatePieceWeight", "generatePieceFromSmallDoor"}, at = @At(value = "FIELD",
            target = S + "totalWeight:I", opcode = Opcodes.GETSTATIC), require = 2)
    private static int eriperf$getTotalWeight() {
        return StrongholdThreadLocals.TOTAL_WEIGHT.get();
    }

    @Redirect(method = {"resetPieces", "generatePieceFromSmallDoor"}, at = @At(value = "FIELD",
            target = S + "imposedPiece:Ljava/lang/Class;", opcode = Opcodes.PUTSTATIC), require = 2)
    private static void eriperf$setImposedPiece(Class<? extends StrongholdPieces.StrongholdPiece> value) {
        StrongholdThreadLocals.IMPOSED_PIECE.set(value);
    }

    @Redirect(method = "generatePieceFromSmallDoor", at = @At(value = "FIELD",
            target = S + "imposedPiece:Ljava/lang/Class;", opcode = Opcodes.GETSTATIC), require = 2)
    private static Class<? extends StrongholdPieces.StrongholdPiece> eriperf$getImposedPiece() {
        return StrongholdThreadLocals.IMPOSED_PIECE.get();
    }
}
