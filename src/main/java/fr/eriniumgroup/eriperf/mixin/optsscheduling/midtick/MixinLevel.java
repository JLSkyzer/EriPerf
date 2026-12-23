/*
 * Ported from C2ME (c2me-opts-scheduling, mid_tick_chunk_tasks.MixinWorld),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.midtick;

import fr.eriniumgroup.eriperf.opts.scheduling.ServerMidTickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
public abstract class MixinLevel {
    @Inject(method = "guardEntityTick", at = @At("TAIL"))
    private void eriperf$afterAnEntity(CallbackInfo ci) {
        if ((Object) this instanceof ServerLevel level) {
            ((ServerMidTickTask) level.getServer()).eriperf$runChunkTaskMidTick(level);
        }
    }
}
