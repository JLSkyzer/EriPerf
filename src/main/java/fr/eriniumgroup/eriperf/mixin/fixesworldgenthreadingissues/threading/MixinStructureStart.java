/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The count of references to a structure start, atomic. */
@Mixin(StructureStart.class)
public class MixinStructureStart {
    private static final String R = "Lnet/minecraft/world/level/levelgen/structure/StructureStart;references:I";

    @Unique
    private final AtomicInteger eriperf$references = new AtomicInteger();

    @Redirect(method = "*", at = @At(value = "FIELD", target = R, opcode = Opcodes.GETFIELD))
    private int eriperf$getReferences(StructureStart start) {
        return this.eriperf$references.get();
    }

    /**
     * The count the start is built with (read from the saved data). C2ME leaves this write alone, so a start that is
     * read back from disk counts from zero again.
     */
    @Redirect(method = "<init>", at = @At(value = "FIELD", target = R, opcode = Opcodes.PUTFIELD))
    private void eriperf$setInitialReferences(StructureStart start, int value) {
        this.eriperf$references.set(value);
    }

    @WrapMethod(method = "addReference")
    private void eriperf$addReference(Operation<Void> original) {
        this.eriperf$references.incrementAndGet();
    }
}
