/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.notickvd;

import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.notickvd.NoTickChunks;
import fr.eriniumgroup.eriperf.notickvd.NoTickDistanceManager;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerChunkCache.class)
public abstract class MixinServerChunkCache {
    @Shadow
    @Final
    private DistanceManager distanceManager;

    /** Their block changes are broadcast with the others; the game still decides what ticks in them. */
    @Redirect(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;getTickingChunk()Lnet/minecraft/world/level/chunk/LevelChunk;"))
    private LevelChunk eriperf$includeChunksThatDoNotTick(ChunkHolder holder) {
        return NoTickChunks.accessible(holder);
    }

    /** Forge's forced ticks were only asked of chunks that tick; a chunk that is merely loaded stays still. */
    @WrapOperation(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/DistanceManager;shouldForceTicks(J)Z", remap = false))
    private boolean eriperf$forcedTicksOnlyWhereTheChunkTicked(DistanceManager manager, long pos,
                                                               Operation<Boolean> original) {
        if (!original.call(manager, pos)) {
            return false;
        }
        LevelChunk chunk = ((ServerChunkCache) (Object) this).getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
        return chunk != null && chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING);
    }

    /** Creatures that do not tick do not count towards the mob cap. */
    @WrapOperation(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getAllEntities()Ljava/lang/Iterable;"))
    private Iterable<Entity> eriperf$countTickingEntitiesOnly(ServerLevel level, Operation<Iterable<Entity>> original) {
        LongSet noTick = ((NoTickDistanceManager) this.distanceManager).eriperf$noTickOnlyChunks();
        Iterable<Entity> entities = original.call(level);
        return noTick.isEmpty() ? entities
                : Iterables.filter(entities, entity -> !noTick.contains(entity.chunkPosition().toLong()));
    }
}
