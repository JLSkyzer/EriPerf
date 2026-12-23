/*
 * Ported from C2ME (c2me-threading-worldgen, MixinChunkStatus), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.threading.worldgen.AskedChunk;
import fr.eriniumgroup.eriperf.threading.worldgen.ParallelGeneration;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/** Above the counters, so that they time the step itself and not its wait for a turn. */
@Mixin(value = ChunkStatus.class, priority = 1100)
public abstract class MixinChunkStatus {
    @WrapMethod(method = "generate")
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> eriperf$takeATurn(
            Executor executor, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
            ThreadedLevelLightEngine light,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> toFull,
            List<ChunkAccess> chunks,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        ChunkStatus status = (ChunkStatus) (Object) this;
        ChunkAccess target = chunks.get(chunks.size() / 2);
        ChunkHolder holder = ((AskedChunk) target).eriperf$takeAsker();
        if (target.getStatus().isOrAfter(status)) {
            return original.call(executor, level, generator, templates, light, toFull, chunks);
        }
        return ParallelGeneration.run(status, level, target.getPos(), holder,
                () -> original.call(executor, level, generator, templates, light, toFull, chunks));
    }
}
