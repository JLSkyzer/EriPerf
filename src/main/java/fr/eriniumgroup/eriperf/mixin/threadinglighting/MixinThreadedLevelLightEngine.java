/*
 * Ported from C2ME (c2me-threading-lighting, MixinServerLightingProvider), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadinglighting;

import net.minecraft.server.level.ThreadedLevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThreadedLevelLightEngine.class)
public abstract class MixinThreadedLevelLightEngine {
    @Shadow
    public abstract void tryScheduleUpdate();

    /** Carries on with what arrived meanwhile instead of waiting for the next call from the server thread. */
    @Inject(method = {"lambda$tryScheduleUpdate$27", "m_215156_"}, at = @At("RETURN"))
    private void eriperf$carryOn(CallbackInfo ci) {
        tryScheduleUpdate();
    }
}
