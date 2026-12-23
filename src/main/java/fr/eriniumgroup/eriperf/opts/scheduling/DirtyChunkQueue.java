/*
 * Ported from C2ME (c2me-opts-scheduling, idle_tasks/autosave/enhanced_autosave/MixinThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.scheduling;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import net.minecraft.world.level.ChunkPos;

import java.util.function.LongSupplier;

/**
 * Chunks changed since their last save. One is due once left alone for the delay, or three delays after its first change
 * if it never is: C2ME would not write such a chunk before the next full save. Chunks are marked from any thread.
 */
public final class DirtyChunkQueue {
    public static final long NONE = ChunkPos.INVALID_CHUNK_POS;

    private final Long2LongLinkedOpenHashMap changedAt = new Long2LongLinkedOpenHashMap();
    private final Long2LongLinkedOpenHashMap firstChangedAt = new Long2LongLinkedOpenHashMap();
    private final long delayMillis;
    private final long longestWaitMillis;
    private final LongSupplier clock;

    public DirtyChunkQueue(long delayMillis, LongSupplier clock) {
        this.delayMillis = delayMillis;
        this.longestWaitMillis = delayMillis > Long.MAX_VALUE / 3 ? Long.MAX_VALUE : delayMillis * 3;
        this.clock = clock;
    }

    public synchronized void changed(long pos) {
        long now = clock.getAsLong();
        changedAt.putAndMoveToLast(pos, now);
        firstChangedAt.putIfAbsent(pos, now);
    }

    /** Takes out one chunk that is due, else {@link #NONE}. */
    public synchronized long pollDue() {
        if (changedAt.isEmpty()) {
            return NONE;
        }
        long now = clock.getAsLong();
        long pos = firstChangedAt.firstLongKey();
        if (now - firstChangedAt.get(pos) < longestWaitMillis) {
            pos = changedAt.firstLongKey();
            if (now - changedAt.get(pos) < delayMillis) {
                return NONE;
            }
        }
        changedAt.remove(pos);
        firstChangedAt.remove(pos);
        return pos;
    }
}
