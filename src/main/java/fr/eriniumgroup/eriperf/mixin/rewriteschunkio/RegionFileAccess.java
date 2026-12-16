/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.rewriteschunkio;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.io.IOException;
import java.nio.ByteBuffer;

/** Writing already compressed bytes into the region file is protected in the game. */
@Mixin(RegionFile.class)
public interface RegionFileAccess {
    @Invoker("write")
    void eriperf$write(ChunkPos pos, ByteBuffer data) throws IOException;
}
