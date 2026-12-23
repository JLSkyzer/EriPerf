/*
 * Ported from C2ME (c2me-opts-scheduling, shutdown.MixinMinecraftServer),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.shutdown;

import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While stopping, tasks get 100 ms between two looks at the chunk maps, not 1. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {
    @Shadow
    private long nextTickTime;

    @Inject(method = "stopServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;waitUntilNextTick()V"))
    private void eriperf$leaveTimeForTasks(CallbackInfo ci) {
        this.nextTickTime = Util.getMillis() + 100L;
    }
}
