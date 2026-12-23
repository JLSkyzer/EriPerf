/*
 * Ported from C2ME (c2me-base, priority.MixinServerChunkManager), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.threading.worldgen.SchedulingManager;
import fr.eriniumgroup.eriperf.threading.worldgen.WorldgenLevel;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

import java.util.function.BooleanSupplier;

@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache {
    @Shadow
    @Final
    public ChunkMap chunkMap;

    /** While the server thread waits for a chunk, that chunk and its neighbours go first. */
    @WrapOperation(method = "getChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void eriperf$firstWhatIsWaitedFor(@Coerce BlockableEventLoop<Runnable> executor, BooleanSupplier done,
                                              Operation<Void> original, int x, int z, ChunkStatus status, boolean load) {
        if (done.getAsBoolean()) {
            original.call(executor, done);
            return;
        }
        SchedulingManager scheduling = ((WorldgenLevel) this.chunkMap).eriperf$scheduling();
        scheduling.setCurrentSyncLoad(new ChunkPos(x, z));
        try {
            original.call(executor, done);
        } finally {
            scheduling.setCurrentSyncLoad(null);
        }
    }
}
