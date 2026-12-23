/*
 * Ported from C2ME (c2me-opts-scheduling, enhanced_autosave.MixinThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.autosave.enhanced;

import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.opts.scheduling.AutoSavingChunkMap;
import fr.eriniumgroup.eriperf.opts.scheduling.DirtyChunkQueue;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.concurrent.CompletableFuture;

@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements AutoSavingChunkMap {
    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> updatingChunkMap;

    @Shadow
    private boolean saveChunkIfNeeded(ChunkHolder holder) {
        throw new AssertionError();
    }

    @Unique
    private final DirtyChunkQueue eriperf$changed =
            new DirtyChunkQueue(Settings.get().autoSaveDelayMillis(), Util::getMillis);

    @Override
    public void eriperf$chunkChanged(ChunkPos pos) {
        this.eriperf$changed.changed(pos.toLong());
    }

    @Override
    public boolean eriperf$saveOneChangedChunk() {
        long pos;
        while ((pos = this.eriperf$changed.pollDue()) != DirtyChunkQueue.NONE) {
            ChunkHolder holder = this.updatingChunkMap.get(pos);
            if (holder == null) {
                continue;
            }
            CompletableFuture<ChunkAccess> saving = holder.getChunkToSave();
            if (saving.isDone()) {
                saveChunkIfNeeded(holder);
                return true;
            }
            // Still being worked on: it waits its turn again once that is over.
            long later = pos;
            saving.whenComplete((chunk, error) -> this.eriperf$changed.changed(later));
        }
        return false;
    }
}
