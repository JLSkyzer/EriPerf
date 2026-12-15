package fr.eriniumgroup.eriperf.mixin.base;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.base.Monitor;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Read only: times each generation step, from the call (most of the work is done before it returns) to the end of the
 * future it returns, or to the error it throws. The arguments, the future and the error are the game's own.
 */
@Mixin(ChunkStatus.class)
public abstract class MixinChunkStatus {
    @WrapMethod(method = "generate")
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> eriperf$time(
            Executor executor, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
            ThreadedLevelLightEngine light,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> toFull,
            List<ChunkAccess> chunks,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        ChunkPos pos = chunks.get(chunks.size() / 2).getPos();
        String status = toString();
        return Monitor.step(status.substring(status.indexOf(':') + 1), level.dimension().location().toString(),
                pos.x, pos.z,
                () -> original.call(executor, level, generator, templates, light, toFull, chunks));
    }
}
