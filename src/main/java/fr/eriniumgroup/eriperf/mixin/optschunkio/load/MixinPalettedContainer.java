package fr.eriniumgroup.eriperf.mixin.optschunkio.load;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import fr.eriniumgroup.eriperf.opts.chunkio.PaletteCounts;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.IntConsumer;

@Mixin(PalettedContainer.class)
public abstract class MixinPalettedContainer {
    /** Not required: a mod that replaces the method keeps its own way of counting. */
    @WrapOperation(method = "count", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/BitStorage;getAll(Ljava/util/function/IntConsumer;)V"))
    private void eriperf$countInAnArray(BitStorage storage, IntConsumer consumer, Operation<Void> original,
                                        @Local Int2IntOpenHashMap counts) {
        if (!PaletteCounts.addTo(storage, counts)) {
            original.call(storage, consumer);
        }
    }
}
