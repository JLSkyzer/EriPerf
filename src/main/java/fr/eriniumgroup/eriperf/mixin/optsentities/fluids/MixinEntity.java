package fr.eriniumgroup.eriperf.mixin.optsentities.fluids;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Shortcuts;
import fr.eriniumgroup.eriperf.opts.entities.EntitySurroundings;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Twice per tick, Forge reads every block an entity is in to find the fluids that push it, then goes through the fluids
 * found with streams, even when there is none. An entity far from any fluid now skips both.
 */
@Mixin(Entity.class)
public abstract class MixinEntity {
    @Shadow(remap = false)
    protected Object2DoubleMap<FluidType> forgeFluidTypeHeight;

    /** With no fluid around, the method only reads. */
    @Inject(method = "updateFluidHeightAndDoFluidPushing(Ljava/util/function/Predicate;)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private void eriperf$skipWhenDry(Predicate<FluidState> shouldUpdate, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (EntitySurroundings.isDry(self)) {
            if (Shortcuts.VERIFY) {
                Shortcuts.FLUIDS.same(EntitySurroundings.isDryBlockByBlock(self), self::toString);
            }
            ci.cancel();
        }
    }

    /** What follows the test multiplies the fall distance by 1 and puts out no fire when the entity is in no fluid. */
    @WrapOperation(method = "updateInWaterStateAndDoFluidPushing",
            at = @At(value = "CONSTANT", args = "classValue=net/minecraft/world/entity/vehicle/Boat"))
    private boolean eriperf$skipWithoutFluid(Object vehicle, Operation<Boolean> original) {
        return this.forgeFluidTypeHeight.isEmpty() || original.call(vehicle);
    }

    @Inject(method = "isInFluidType(Ljava/util/function/BiPredicate;Z)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void eriperf$inNoFluid(BiPredicate<FluidType, Double> predicate, boolean forAllTypes,
                                   CallbackInfoReturnable<Boolean> cir) {
        if (this.forgeFluidTypeHeight.isEmpty()) {
            cir.setReturnValue(forAllTypes);
        }
    }

    @Inject(method = "getMaxHeightFluidType", at = @At("HEAD"), cancellable = true, remap = false)
    private void eriperf$noHighestFluid(CallbackInfoReturnable<FluidType> cir) {
        if (this.forgeFluidTypeHeight.isEmpty()) {
            cir.setReturnValue(ForgeMod.EMPTY_TYPE.get());
        }
    }
}
