/*
 * Ported from C2ME (c2me-threading-worldgen, progresslogger), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LoggerChunkProgressListener.class)
public abstract class MixinLoggerChunkProgressListener {
    /** The spawn area's progress is now reported from several threads. */
    @WrapMethod(method = "onStatusChange")
    private void eriperf$oneAtATime(ChunkPos pos, @Nullable ChunkStatus status, Operation<Void> original) {
        synchronized (this) {
            original.call(pos, status);
        }
    }
}
