/*
 * Ported from C2ME (c2me-fixes-chunkio-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixeschunkiothreadingissues;

import java.util.concurrent.Executor;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chunk map's visible holders are brought up to date before a holder updates its futures. */
@Mixin(ChunkHolder.class)
public class MixinChunkHolder {
    @Inject(method = "updateFutures", at = @At("HEAD"))
    private void eriperf$promoteBeforeUpdate(ChunkMap map, Executor executor, CallbackInfo ci) {
        ((ChunkMapInvoker) map).eriperf$promoteChunkMap();
    }
}
