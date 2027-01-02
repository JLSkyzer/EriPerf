package fr.eriniumgroup.eriperf.mixin.optsentities.support;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Shortcuts;
import fr.eriniumgroup.eriperf.opts.entities.EntitySurroundings;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On each move, the game reads 27 blocks or more to find the one an entity stands on; most often one is enough. */
@Mixin(Entity.class)
public abstract class MixinEntity {
    @WrapOperation(method = "checkSupportingBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;findSupportingBlock(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/Optional;"))
    @SuppressWarnings("OptionalAssignedToNull")
    private Optional<BlockPos> eriperf$readOnlyWhatTheBoxTouches(Level level, Entity entity, AABB box,
                                                                 Operation<Optional<BlockPos>> original) {
        Optional<BlockPos> found = EntitySurroundings.findSupportingBlock(level, entity, box);
        if (found == null) {
            return original.call(level, entity, box);
        }
        if (Shortcuts.VERIFY) {
            Optional<BlockPos> expected = original.call(level, entity, box);
            Shortcuts.SUPPORTING_BLOCK.same(expected.equals(found), () -> entity + ": " + found + ", game " + expected);
        }
        return found;
    }
}
