/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.rewriteschunkio;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.io.IOException;

/** The game keeps the lookup of a chunk's region file to itself. */
@Mixin(RegionFileStorage.class)
public interface RegionFileStorageAccess {
    @Invoker("getRegionFile")
    RegionFile eriperf$getRegionFile(ChunkPos pos) throws IOException;
}
