/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkMap.class)
public class MixinChunkMap {
    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    /** The ticket that keeps a chunk's light is added by the main thread, which owns the ticket tables. */
    @WrapOperation(method = "schedule", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap$DistanceManager;addTicket(Lnet/minecraft/server/level/TicketType;Lnet/minecraft/world/level/ChunkPos;ILjava/lang/Object;)V"))
    private <T> void eriperf$addLightTicketOnTheMainThread(ChunkMap.DistanceManager manager, TicketType<T> type,
            ChunkPos pos, int level, T argument, Operation<Void> original) {
        if (this.mainThreadExecutor.isSameThread()) {
            original.call(manager, type, pos, level, argument);
        } else {
            this.mainThreadExecutor.execute(() -> original.call(manager, type, pos, level, argument));
        }
    }

    /** The profiler is the main thread's: a generation worker must not push to it. */
    @Redirect(method = "scheduleChunkGeneration", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getProfiler()Lnet/minecraft/util/profiling/ProfilerFiller;"))
    private ProfilerFiller eriperf$noProfilerOffThread(net.minecraft.server.level.ServerLevel level) {
        return InactiveProfiler.INSTANCE;
    }
}
