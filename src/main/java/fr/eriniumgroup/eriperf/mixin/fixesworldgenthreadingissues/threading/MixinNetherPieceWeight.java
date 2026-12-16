/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import fr.eriniumgroup.eriperf.fixes.worldgen.PieceCount;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(NetherFortressPieces.PieceWeight.class)
public class MixinNetherPieceWeight implements PieceCount {
    private static final String W = "Lnet/minecraft/world/level/levelgen/structure/structures/NetherFortressPieces$PieceWeight;";

    @Unique
    private final ThreadLocal<Integer> eriperf$placeCount = ThreadLocal.withInitial(() -> 0);

    @Redirect(method = "*", at = @At(value = "FIELD", target = W + "placeCount:I", opcode = Opcodes.GETFIELD), require = 2)
    private int eriperf$getPlaceCount(NetherFortressPieces.PieceWeight weight) {
        return this.eriperf$placeCount.get();
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = W + "placeCount:I", opcode = Opcodes.PUTFIELD), require = 0, expect = 0)
    private void eriperf$setPlaceCount(NetherFortressPieces.PieceWeight weight, int value) {
        if (value == 0) {
            this.eriperf$placeCount.remove();
        } else {
            this.eriperf$placeCount.set(value);
        }
    }

    @Override
    public ThreadLocal<Integer> eriperf$placeCountOfThread() {
        return this.eriperf$placeCount;
    }
}
