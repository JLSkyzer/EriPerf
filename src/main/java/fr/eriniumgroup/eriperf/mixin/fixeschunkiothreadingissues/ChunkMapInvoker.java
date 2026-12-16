/*
 * Ported from C2ME (c2me-fixes-chunkio-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixeschunkiothreadingissues;

import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The game keeps {@code promoteChunkMap} to itself. */
@Mixin(ChunkMap.class)
public interface ChunkMapInvoker {
    @Invoker("promoteChunkMap")
    boolean eriperf$promoteChunkMap();
}
