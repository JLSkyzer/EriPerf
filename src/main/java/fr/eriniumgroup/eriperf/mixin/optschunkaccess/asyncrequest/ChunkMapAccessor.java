/*
 * Ported from C2ME (c2me-opts-chunk-access, async_chunk_request.MixinServerChunkManager),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkaccess.asyncrequest;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
    @Accessor("mainThreadExecutor")
    BlockableEventLoop<Runnable> eriperf$mainThreadExecutor();
}
