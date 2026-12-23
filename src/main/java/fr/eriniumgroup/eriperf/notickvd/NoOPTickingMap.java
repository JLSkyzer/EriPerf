/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.notickvd;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.TickingTracker;
import net.minecraft.world.level.ChunkPos;

/**
 * The game keeps a second set of distances to decide what ticks. With player tickets limited to the simulation
 * distance, a chunk's own level decides: this one keeps nothing and answers with it.
 */
public final class NoOPTickingMap extends TickingTracker {
    private final NoTickSystem system;

    public NoOPTickingMap(NoTickSystem system) {
        this.system = system;
    }

    @Override
    public void addTicket(long pos, Ticket<?> ticket) {
    }

    @Override
    public void removeTicket(long pos, Ticket<?> ticket) {
    }

    @Override
    public <T> void addTicket(TicketType<T> type, ChunkPos pos, int level, T value) {
    }

    @Override
    public <T> void removeTicket(TicketType<T> type, ChunkPos pos, int level, T value) {
    }

    @Override
    public void replacePlayerTicketsLevel(int level) {
    }

    @Override
    protected int getLevel(long pos) {
        ChunkHolder holder = this.system.holder(pos);
        return holder == null ? ChunkLevel.MAX_LEVEL + 1 : holder.getTicketLevel();
    }

    @Override
    public int getLevel(ChunkPos pos) {
        return getLevel(pos.toLong());
    }

    @Override
    public void runAllUpdates() {
    }

    @Override
    public String getTicketDebugString(long pos) {
        return "no-op";
    }
}
