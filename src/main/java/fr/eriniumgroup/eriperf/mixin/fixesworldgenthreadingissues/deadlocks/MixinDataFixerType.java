/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.deadlocks;

import com.mojang.datafixers.types.Type;
import fr.eriniumgroup.eriperf.fixes.worldgen.CFUtil;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The data fixer waits for a future that a pool thread may have to compute itself: wait without holding the thread. */
@Mixin(value = Type.class, remap = false)
public class MixinDataFixerType {
    @Redirect(method = "rewrite", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"), remap = false)
    private <T> T eriperf$joinWithoutBlocking(CompletableFuture<T> future) {
        return CFUtil.join(future);
    }
}
