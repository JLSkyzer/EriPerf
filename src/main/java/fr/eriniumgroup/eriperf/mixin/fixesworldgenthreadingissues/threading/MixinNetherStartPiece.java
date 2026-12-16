/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import java.util.Collections;
import java.util.List;
import fr.eriniumgroup.eriperf.fixes.worldgen.PieceCount;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetherFortressPieces.StartPiece.class)
public class MixinNetherStartPiece {
    @Shadow
    public List<NetherFortressPieces.PieceWeight> availableBridgePieces;
    @Shadow
    public List<NetherFortressPieces.PieceWeight> availableCastlePieces;

    @Redirect(method = "<init>(Lnet/minecraft/util/RandomSource;II)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/structure/structures/NetherFortressPieces$PieceWeight;placeCount:I",
            opcode = Opcodes.PUTFIELD), require = 2)
    private void eriperf$resetPlaceCount(NetherFortressPieces.PieceWeight weight, int value) {
        ThreadLocal<Integer> count = ((PieceCount) weight).eriperf$placeCountOfThread();
        if (value == 0) {
            count.remove();
        } else {
            count.set(value);
        }
    }

    @Inject(method = "<init>*", at = @At("RETURN"))
    private void eriperf$synchronizeLists(CallbackInfo ci) {
        // The constructor that reads the piece from its saved data leaves the lists null.
        if (this.availableBridgePieces != null) {
            this.availableBridgePieces = Collections.synchronizedList(this.availableBridgePieces);
        }
        if (this.availableCastlePieces != null) {
            this.availableCastlePieces = Collections.synchronizedList(this.availableCastlePieces);
        }
    }
}
