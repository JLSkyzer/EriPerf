/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues.asynccatchers;

import java.util.ConcurrentModificationException;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
public class MixinServerChunkCache {
    @Shadow
    @Final
    Thread mainThread;

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;Z)V", at = @At("HEAD"))
    private void eriperf$noAsyncTick(CallbackInfo ci) {
        if (Thread.currentThread() != this.mainThread) {
            ConcurrentModificationException exception = new ConcurrentModificationException("Async ticking server chunk cache");
            exception.printStackTrace();
            throw exception;
        }
    }
}
