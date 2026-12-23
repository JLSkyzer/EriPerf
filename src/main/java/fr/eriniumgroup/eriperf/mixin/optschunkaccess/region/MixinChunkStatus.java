/*
 * Ported from C2ME (c2me-opts-chunk-access, region_capture.MixinChunkStatus),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkaccess.region;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.opts.chunkaccess.WorldgenNeighbours;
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

/** Below the parallel generation's priority, so that it is inside its wrapper: on the thread that runs the step. */
@Mixin(value = ChunkStatus.class, priority = 990)
public abstract class MixinChunkStatus {
    @WrapMethod(method = "generate")
    private CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> eriperf$rememberTheNeighbours(
            Executor executor, ServerLevel level, ChunkGenerator generator, StructureTemplateManager templates,
            ThreadedLevelLightEngine light,
            Function<ChunkAccess, CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> toFull,
            List<ChunkAccess> chunks,
            Operation<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        WorldgenNeighbours before = WorldgenNeighbours.enter(level, chunks);
        try {
            return original.call(executor, level, generator, templates, light, toFull, chunks);
        } finally {
            WorldgenNeighbours.leave(before);
        }
    }
}
