/*
 * Ported from C2ME (c2me-fixes-general-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesgeneralthreadingissues.asynccatchers;

import java.util.ConcurrentModificationException;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Saving from another thread than the server's is a bug of the caller: it is reported and refused. */
@Mixin(MinecraftServer.class)
public class MixinMinecraftServer {
    @Shadow
    @Final
    private Thread serverThread;

    @Inject(method = "saveAllChunks", at = @At("HEAD"))
    private void eriperf$noAsyncSaveAllChunks(boolean suppressLog, boolean flush, boolean force,
            CallbackInfoReturnable<Boolean> cir) {
        if (Thread.currentThread() != this.serverThread) {
            ConcurrentModificationException exception =
                    new ConcurrentModificationException("Attempted to call MinecraftServer#saveAllChunks async");
            exception.printStackTrace();
            throw exception;
        }
    }

    @Inject(method = "saveEverything", at = @At("HEAD"))
    private void eriperf$noAsyncSaveEverything(boolean suppressLog, boolean flush, boolean force,
            CallbackInfoReturnable<Boolean> cir) {
        if (Thread.currentThread() != this.serverThread) {
            ConcurrentModificationException exception =
                    new ConcurrentModificationException("Attempted to call MinecraftServer#saveEverything async");
            exception.printStackTrace();
            throw exception;
        }
    }
}
