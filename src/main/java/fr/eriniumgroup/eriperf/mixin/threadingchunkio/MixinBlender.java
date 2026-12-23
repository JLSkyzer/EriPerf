/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.threading.chunkio.BlendingAware;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.CompletableFuture;

/** Generation uses what was found out when the chunk was loaded instead of scanning then. */
@Mixin(Blender.class)
public class MixinBlender {
    @WrapOperation(method = "of", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/WorldGenRegion;isOldChunkAround(Lnet/minecraft/world/level/ChunkPos;I)Z"))
    private static boolean eriperf$foundAtLoad(WorldGenRegion region, ChunkPos pos, int range, Operation<Boolean> original) {
        ChunkAccess center = region.getChunk(pos.x, pos.z);
        if (center instanceof BlendingAware aware) {
            CompletableFuture<Boolean> found = aware.eriperf$needBlending();
            if (found != null) {
                Boolean need = found.exceptionally(error -> null).join();
                if (need != null) {
                    return need;
                }
            }
        }
        return original.call(region, pos, range);
    }
}
