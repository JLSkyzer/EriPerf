/*
 * Ported from C2ME (c2me-opts-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkio.cache;

import fr.eriniumgroup.eriperf.base.Settings;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;
import java.util.Map;

/**
 * Caps the chunks the game's own writer keeps in memory while waiting for the disk. Only matters while
 * {@code rewrites-chunkio} is off: its replacement is not affected (it never calls these methods).
 */
@Mixin(value = IOWorker.class, priority = 990)
public abstract class MixinIOWorker {
    @Shadow
    @Final
    private Map<ChunkPos, IOWorker.PendingStore> pendingWrites;

    @Shadow
    @Final
    private static Logger LOGGER;

    @Shadow
    protected abstract void runStore(ChunkPos pos, IOWorker.PendingStore store);

    /**
     * The task that runs every queued request on the writer's thread. It is a lambda: it has no name in the game's
     * mappings, so both the development name and the one of the shipped game are given.
     */
    @Inject(method = {"lambda$submitTask$13", "m_223468_"}, at = @At("HEAD"))
    private void eriperf$preTask(CallbackInfo ci) {
        eriperf$checkHardLimit();
    }

    @Inject(method = "storePendingChunk", at = @At("HEAD"))
    private void eriperf$onStorePendingChunk(CallbackInfo ci) {
        if (!this.pendingWrites.isEmpty()) {
            eriperf$checkHardLimit();
            long soft = Settings.get().chunkDataCacheSoftLimit();
            if (this.pendingWrites.size() >= soft) {
                int writeFrequency = Math.min(1, (this.pendingWrites.size() - (int) soft) / 16);
                for (int i = 0; i < writeFrequency; i++) {
                    eriperf$writeOne();
                }
            }
        }
    }

    @Unique
    private void eriperf$checkHardLimit() {
        Settings settings = Settings.get();
        if (this.pendingWrites.size() >= settings.chunkDataCacheLimit()) {
            LOGGER.warn("Chunk data cache size exceeded hard limit ({} >= {}), forcing writes to disk (raise optschunkio.chunkDataCacheLimit in eriperf.toml)",
                    this.pendingWrites.size(), settings.chunkDataCacheLimit());
            while (this.pendingWrites.size() >= settings.chunkDataCacheSoftLimit() * 0.75) { // using the soft limit is intentional
                eriperf$writeOne();
            }
        }
    }

    @Unique
    private void eriperf$writeOne() {
        // TODO [VanillaCopy] storePendingChunk
        Iterator<Map.Entry<ChunkPos, IOWorker.PendingStore>> iterator = this.pendingWrites.entrySet().iterator();
        if (iterator.hasNext()) {
            Map.Entry<ChunkPos, IOWorker.PendingStore> entry = iterator.next();
            iterator.remove();
            this.runStore(entry.getKey(), entry.getValue());
        }
    }
}
