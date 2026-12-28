/*
 * Ported from C2ME (c2me-opts-scheduling, mid_tick_chunk_tasks.MixinMinecraftServer),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.midtick;

import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.opts.scheduling.MidTickBudget;
import fr.eriniumgroup.eriperf.opts.scheduling.ServerMidTickTask;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer implements ServerMidTickTask {
    @Shadow
    @Final
    private Thread serverThread;

    @Unique
    private final long eriperf$midTickInterval = Settings.get().midTickChunkTasksInterval();

    @Unique
    private long eriperf$lastMidTickTask = System.nanoTime();

    @Unique
    private final MidTickBudget eriperf$midTickBudget = new MidTickBudget(Settings.get().midTickChunkTasksBudget());

    @Override
    public void eriperf$runChunkTaskMidTick(ServerLevel level) {
        if (Thread.currentThread() != this.serverThread) {
            return;
        }
        long start = System.nanoTime();
        if (start - this.eriperf$lastMidTickTask < this.eriperf$midTickInterval
                || !this.eriperf$midTickBudget.allows(((MinecraftServer) (Object) this).getTickCount())) {
            return;
        }
        level.getChunkSource().pollTask();
        // Counted from the end of the task: from its start, a long one would let the next run at once.
        this.eriperf$lastMidTickTask = System.nanoTime();
        this.eriperf$midTickBudget.spent(this.eriperf$lastMidTickTask - start);
    }
}
