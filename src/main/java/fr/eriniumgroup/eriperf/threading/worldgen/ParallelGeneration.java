/*
 * Ported from C2ME (c2me-threading-worldgen, ChunkStatusUtils and MixinChunkStatus), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.base.WorkerPool;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

/** Runs the generation steps of chunks on the worker threads, each alone with the neighbours it writes to. */
public final class ParallelGeneration {
    private static final Executor SCHEDULER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "EriPerf scheduler");
        thread.setDaemon(true);
        return thread;
    });

    private static final Executor ON_A_WORKER = task -> {
        if (WorkerPool.isWorker(Thread.currentThread())) {
            task.run();
        } else {
            WorkerPool.get().execute(task);
        }
    };

    private ParallelGeneration() {
    }

    public static SchedulingManager newScheduler() {
        return new SchedulingManager(SCHEDULER, ON_A_WORKER, Settings.get().threads().threads() * 2,
                ChunkLevel.MAX_LEVEL + 2);
    }

    private enum Kind {
        PARALLEL, ONE_AT_A_TIME, AS_IS
    }

    private static Kind kind(ChunkStatus status) {
        Settings.WorldgenStep step = step(status);
        if (step != null) {
            return Settings.get().oneAtATime().contains(step) ? Kind.ONE_AT_A_TIME : Kind.PARALLEL;
        }
        // These only hand over to the light thread.
        if (status == ChunkStatus.INITIALIZE_LIGHT || status == ChunkStatus.LIGHT) {
            return Kind.AS_IS;
        }
        // SPAWN fires Forge's spawn events, which mods receive one at a time today (C2ME runs it in parallel); a step
        // added by another mod is not known to be safe either.
        return Kind.ONE_AT_A_TIME;
    }

    /** Null for a step that is never run side by side, or that only hands over. */
    @Nullable
    private static Settings.WorldgenStep step(ChunkStatus status) {
        if (status == ChunkStatus.STRUCTURE_STARTS) {
            return Settings.WorldgenStep.STRUCTURE_STARTS;
        }
        if (status == ChunkStatus.STRUCTURE_REFERENCES) {
            return Settings.WorldgenStep.STRUCTURE_REFERENCES;
        }
        if (status == ChunkStatus.BIOMES) {
            return Settings.WorldgenStep.BIOMES;
        }
        if (status == ChunkStatus.NOISE) {
            return Settings.WorldgenStep.NOISE;
        }
        if (status == ChunkStatus.SURFACE) {
            return Settings.WorldgenStep.SURFACE;
        }
        if (status == ChunkStatus.CARVERS) {
            return Settings.WorldgenStep.CARVERS;
        }
        return status == ChunkStatus.FEATURES ? Settings.WorldgenStep.FEATURES : null;
    }

    private static int lockRadius(ChunkStatus status) {
        if (!Settings.get().reduceLockRadius()) {
            return status.getRange();
        }
        if (status == ChunkStatus.LIGHT) {
            return 1;
        }
        return LockRadius.reduced(status.getRange(), ChunkStatus.getDistance(status),
                distance -> ChunkStatus.getStatusAroundFullChunk(distance).getIndex(), ChunkStatus.BIOMES.getIndex());
    }

    public static CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> run(
            ChunkStatus status, ServerLevel level, ChunkPos pos, @Nullable ChunkHolder holder,
            Supplier<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> step) {
        WorldgenLevel worldgen = (WorldgenLevel) level.getChunkSource().chunkMap;
        if (holder != null && !ChunkLevel.generationStatus(holder.getTicketLevel()).isOrAfter(status)) {
            worldgen.eriperf$dropLightTicket(pos);
            return ChunkHolder.UNLOADED_CHUNK_FUTURE;
        }
        // FULL only hands over to the server thread. A chunk lock or a running slot held until that thread answers
        // would hang it when a mod asks for a neighbour from a chunk load event (C2ME holds both).
        if (status == ChunkStatus.FULL) {
            return step.get();
        }
        int radius = lockRadius(status);
        long[] locks = new long[(2 * radius + 1) * (2 * radius + 1)];
        int i = 0;
        for (int x = pos.x - radius; x <= pos.x + radius; x++) {
            for (int z = pos.z - radius; z <= pos.z + radius; z++) {
                locks[i++] = ChunkPos.asLong(x, z);
            }
        }
        Kind kind = kind(status);
        Supplier<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> dispatched = switch (kind) {
            case PARALLEL -> () -> CompletableFuture.supplyAsync(step, WorkerPool.get()).thenCompose(Function.identity());
            case ONE_AT_A_TIME -> () -> worldgen.eriperf$serial().run(step, WorkerPool.get());
            case AS_IS -> step;
        };
        // Light runs on its own thread: it does not hold a slot while it waits there.
        return new NeighborLockingTask<>(worldgen.eriperf$scheduling(), pos.toLong(), locks, dispatched,
                status == ChunkStatus.LIGHT)
                .getFuture()
                .exceptionally(error -> failed(status, level, pos, error));
    }

    /** A step that throws crashes the server thread as the game's own does, instead of leaving a chunk stuck unsaid. */
    private static Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure> failed(ChunkStatus status, ServerLevel level,
                                                                              ChunkPos pos, Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof CancellationException) {
            return ChunkHolder.UNLOADED_CHUNK;
        }
        CrashReport report = CrashReport.forThrowable(cause, "Exception generating new chunk");
        CrashReportCategory category = report.addCategory("Chunk to be generated");
        category.setDetail("Location", pos.x + "," + pos.z);
        category.setDetail("Status", status.toString());
        category.setDetail("Generator", level.getChunkSource().getGenerator().toString());
        ReportedException crash = new ReportedException(report);
        level.getServer().execute(() -> {
            throw crash;
        });
        throw crash;
    }
}
