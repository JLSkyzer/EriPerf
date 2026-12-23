/*
 * Ported from C2ME (c2me-opts-scheduling, mid_tick_chunk_tasks.MixinServerWorld),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.midtick;

import fr.eriniumgroup.eriperf.opts.scheduling.ServerMidTickTask;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class MixinServerLevel {
    @Inject(method = {"tickBlock", "tickFluid"}, at = @At("RETURN"), require = 2)
    private void eriperf$afterAScheduledTick(CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        ((ServerMidTickTask) level.getServer()).eriperf$runChunkTaskMidTick(level);
    }
}
