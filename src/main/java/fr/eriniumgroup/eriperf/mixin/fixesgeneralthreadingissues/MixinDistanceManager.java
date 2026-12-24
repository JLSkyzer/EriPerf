/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(DistanceManager.class)
public class MixinDistanceManager {
    /**
     * The holders to update are copied first: updating one can change the set that is being walked. A wrap and not a
     * redirect: Canary redirects the same call, and two redirects cannot share it.
     */
    @SuppressWarnings("unchecked")
    @WrapOperation(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Ljava/util/Set;forEach(Ljava/util/function/Consumer;)V"))
    private <T> void eriperf$walkACopy(Set<T> instance, Consumer<T> consumer, Operation<Void> original) {
        if (instance.isEmpty()) {
            return;
        }
        for (Object object : instance.toArray()) {
            consumer.accept((T) object);
        }
    }
}
