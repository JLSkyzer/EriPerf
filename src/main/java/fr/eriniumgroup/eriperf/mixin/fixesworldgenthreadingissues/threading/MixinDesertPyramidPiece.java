/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import java.util.concurrent.atomic.AtomicReferenceArray;
import fr.eriniumgroup.eriperf.fixes.worldgen.ChestFlags;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The four "chest placed" flags, as atomic values. */
@Mixin(DesertPyramidPiece.class)
public abstract class MixinDesertPyramidPiece {
    /**
     * Starts at false, not null: the constructor that reads the piece from its saved data sets the flags before the
     * constructor ends, and a flag that was saved as true must stay true. (C2ME fills the nulls at the end of the
     * constructor, which loses the flags it has just read.)
     */
    @Unique
    private final AtomicReferenceArray<Boolean> eriperf$hasPlacedChest =
            ChestFlags.allFalse();

    @Redirect(method = "*", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/structure/structures/DesertPyramidPiece;hasPlacedChest:[Z",
            opcode = Opcodes.GETFIELD, args = "array=set"))
    private void eriperf$setHasPlacedChest(boolean[] array, int index, boolean value) {
        this.eriperf$hasPlacedChest.set(index, value);
    }

    @Redirect(method = "*", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/levelgen/structure/structures/DesertPyramidPiece;hasPlacedChest:[Z",
            opcode = Opcodes.GETFIELD, args = "array=get"))
    private boolean eriperf$getHasPlacedChest(boolean[] array, int index) {
        return this.eriperf$hasPlacedChest.get(index);
    }
}
