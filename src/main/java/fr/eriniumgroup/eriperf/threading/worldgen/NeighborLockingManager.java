/*
 * Ported from C2ME (c2me-base, NeighborLockingManager), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.worldgen;

import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/** Which chunks are being worked on, and who waits for them. Not thread safe. */
public final class NeighborLockingManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf");
    private final Long2ReferenceOpenHashMap<List<Runnable>> locks = new Long2ReferenceOpenHashMap<>();

    public boolean isLocked(long pos) {
        return locks.containsKey(pos);
    }

    public void acquireLock(long pos) {
        if (locks.putIfAbsent(pos, new ArrayList<>(2)) != null) {
            throw new IllegalStateException("Already locked: " + new ChunkPos(pos));
        }
    }

    public void releaseLock(long pos) {
        List<Runnable> listeners = locks.remove(pos);
        if (listeners == null) {
            throw new IllegalStateException("Not locked: " + new ChunkPos(pos));
        }
        for (Runnable listener : listeners) {
            try {
                listener.run();
            } catch (Throwable t) {
                LOGGER.error("Failed to notify the release of chunk {}", new ChunkPos(pos), t);
            }
        }
    }

    public void addReleaseListener(long pos, Runnable listener) {
        List<Runnable> listeners = locks.get(pos);
        if (listeners == null) {
            throw new IllegalStateException("Not locked: " + new ChunkPos(pos));
        }
        listeners.add(listener);
    }
}
