/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues.asynccatchers;

import java.util.ConcurrentModificationException;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public class MixinChunkMap {
    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    @Inject(method = "addEntity", at = @At("HEAD"))
    private void eriperf$noAsyncEntityAdd(CallbackInfo ci) {
        if (!this.mainThreadExecutor.isSameThread()) {
            ConcurrentModificationException exception = new ConcurrentModificationException("Async entity load");
            exception.printStackTrace();
            throw exception;
        }
    }

    @Inject(method = "removeEntity", at = @At("HEAD"))
    private void eriperf$noAsyncEntityRemove(CallbackInfo ci) {
        if (!this.mainThreadExecutor.isSameThread()) {
            ConcurrentModificationException exception = new ConcurrentModificationException("Async entity unload");
            exception.printStackTrace();
            throw exception;
        }
    }
}
