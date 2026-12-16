/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.levelgen.structure.structures.JungleTemplePiece;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The four flags of the temple, atomic. A flag only ever goes from false to true, as in C2ME. */
@Mixin(JungleTemplePiece.class)
public class MixinJungleTemplePiece {
    @Unique
    private final AtomicBoolean eriperf$placedMainChest = new AtomicBoolean();
    @Unique
    private final AtomicBoolean eriperf$placedHiddenChest = new AtomicBoolean();
    @Unique
    private final AtomicBoolean eriperf$placedTrap1 = new AtomicBoolean();
    @Unique
    private final AtomicBoolean eriperf$placedTrap2 = new AtomicBoolean();

    private static final String T = "Lnet/minecraft/world/level/levelgen/structure/structures/JungleTemplePiece;";

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedMainChest:Z", opcode = Opcodes.PUTFIELD))
    private void eriperf$setMainChest(JungleTemplePiece piece, boolean value) {
        this.eriperf$placedMainChest.compareAndSet(false, value);
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedMainChest:Z", opcode = Opcodes.GETFIELD))
    private boolean eriperf$getMainChest(JungleTemplePiece piece) {
        return this.eriperf$placedMainChest.get();
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedHiddenChest:Z", opcode = Opcodes.PUTFIELD))
    private void eriperf$setHiddenChest(JungleTemplePiece piece, boolean value) {
        this.eriperf$placedHiddenChest.compareAndSet(false, value);
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedHiddenChest:Z", opcode = Opcodes.GETFIELD))
    private boolean eriperf$getHiddenChest(JungleTemplePiece piece) {
        return this.eriperf$placedHiddenChest.get();
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedTrap1:Z", opcode = Opcodes.PUTFIELD))
    private void eriperf$setTrap1(JungleTemplePiece piece, boolean value) {
        this.eriperf$placedTrap1.compareAndSet(false, value);
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedTrap1:Z", opcode = Opcodes.GETFIELD))
    private boolean eriperf$getTrap1(JungleTemplePiece piece) {
        return this.eriperf$placedTrap1.get();
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedTrap2:Z", opcode = Opcodes.PUTFIELD))
    private void eriperf$setTrap2(JungleTemplePiece piece, boolean value) {
        this.eriperf$placedTrap2.compareAndSet(false, value);
    }

    @Redirect(method = "*", at = @At(value = "FIELD", target = T + "placedTrap2:Z", opcode = Opcodes.GETFIELD))
    private boolean eriperf$getTrap2(JungleTemplePiece piece) {
        return this.eriperf$placedTrap2.get();
    }
}
