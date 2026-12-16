/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces.SimpleGrid;

/** The woodland mansion's flag grid, safe for several threads (C2ME's {@code ConcurrentFlagMatrix}). */
public final class ConcurrentFlagMatrix extends SimpleGrid {
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public ConcurrentFlagMatrix(int width, int height, int valueIfOutside) {
        super(width, height, valueIfOutside);
    }

    @Override
    public void set(int x, int y, int value) {
        lock.writeLock().lock();
        try {
            super.set(x, y, value);
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public void set(int x0, int y0, int x1, int y1, int value) {
        lock.writeLock().lock();
        try {
            super.set(x0, y0, x1, y1, value);
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public int get(int x, int y) {
        lock.readLock().lock();
        try {
            return super.get(x, y);
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public void setif(int x, int y, int expected, int newValue) {
        // As the game does, but each step is locked on its own, as in C2ME.
        if (this.get(x, y) == expected) {
            this.set(x, y, newValue);
        }
    }

    @Override
    public boolean edgesTo(int x, int y, int value) {
        lock.readLock().lock();
        try {
            return super.edgesTo(x, y, value);
        } finally {
            lock.readLock().unlock();
        }
    }
}
