/*
 * Ported from C2ME (c2me-threading-lighting, MixinThreadedAnvilChunkStorage), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadinglighting;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.util.thread.ProcessorMailbox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    @Unique
    private static final AtomicInteger eriperf$serial = new AtomicInteger();

    @Unique
    private ExecutorService eriperf$lightThread;

    /** The light of each level gets a thread of its own instead of waiting for the shared pool. */
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/thread/ProcessorMailbox;create(Ljava/util/concurrent/Executor;Ljava/lang/String;)Lnet/minecraft/util/thread/ProcessorMailbox;"))
    private ProcessorMailbox<Runnable> eriperf$lightOnItsOwnThread(Executor executor, String name,
                                                                   Operation<ProcessorMailbox<Runnable>> original) {
        if (!"light".equals(name)) {
            return original.call(executor, name);
        }
        String thread = "EriPerf light #" + eriperf$serial.incrementAndGet();
        this.eriperf$lightThread = Executors.newSingleThreadExecutor(task -> {
            Thread created = new Thread(task, thread);
            created.setDaemon(true);
            created.setPriority(Thread.NORM_PRIORITY - 1);
            return created;
        });
        return original.call(this.eriperf$lightThread, name);
    }

    @Inject(method = "close", at = @At("RETURN"))
    private void eriperf$stopTheLightThread(CallbackInfo ci) {
        this.eriperf$lightThread.shutdown();
    }
}
