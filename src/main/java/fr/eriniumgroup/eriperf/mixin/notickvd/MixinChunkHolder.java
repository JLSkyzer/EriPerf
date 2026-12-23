/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.notickvd;

import fr.eriniumgroup.eriperf.notickvd.NoTickChunks;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Changes to a chunk that does not tick are sent too. */
@Mixin(ChunkHolder.class)
public abstract class MixinChunkHolder {
    @Redirect(method = {"blockChanged", "sectionLightChanged"}, require = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;getTickingChunk()Lnet/minecraft/world/level/chunk/LevelChunk;"))
    private LevelChunk eriperf$completeIsEnough(ChunkHolder holder) {
        return NoTickChunks.accessible(holder);
    }
}
