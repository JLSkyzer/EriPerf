/*
 * Ported from C2ME (c2me-threading-worldgen, MixinChunkGenerator), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.eriniumgroup.eriperf.threading.worldgen.InvokingExecutorService;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.concurrent.ExecutorService;

@Mixin(ChunkGenerator.class)
public abstract class MixinChunkGenerator {
    /** The step is already on a worker thread: its work stays there, inside its turn. */
    @ModifyExpressionValue(method = "createBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Util;backgroundExecutor()Ljava/util/concurrent/ExecutorService;"))
    private ExecutorService eriperf$stayOnTheStepsThread(ExecutorService background) {
        return InvokingExecutorService.INSTANCE;
    }
}
