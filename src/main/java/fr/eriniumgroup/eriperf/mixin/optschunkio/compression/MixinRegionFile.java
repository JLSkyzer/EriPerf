/*
 * Ported from C2ME (c2me-opts-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkio.compression;

import fr.eriniumgroup.eriperf.opts.chunkio.ChunkCompression;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The compression a region file gives the chunks it saves; applied only when the configuration asks for another one. */
@Mixin(RegionFile.class)
public class MixinRegionFile {
    @Redirect(method = "<init>(Ljava/nio/file/Path;Ljava/nio/file/Path;Z)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/level/chunk/storage/RegionFileVersion;VERSION_DEFLATE:Lnet/minecraft/world/level/chunk/storage/RegionFileVersion;",
                    opcode = Opcodes.GETSTATIC))
    private static RegionFileVersion eriperf$defaultCompression() {
        return ChunkCompression.current();
    }
}
