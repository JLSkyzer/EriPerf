/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.notickvd;

import fr.eriniumgroup.eriperf.mixin.notickvd.TicketAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.SortedArraySet;

/** The chunks the game's own tickets load: those are not "no tick only". Only the no-tick thread calls in. */
final class NormalTicketDistanceMap extends net.minecraft.server.level.ChunkTracker {
    private static final int FULL = ChunkLevel.byStatus(FullChunkStatus.FULL);
    private static final int NONE = FULL + 2;

    private final Long2IntOpenHashMap levels = new Long2IntOpenHashMap();
    private final Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> tickets = new Long2ObjectOpenHashMap<>();

    NormalTicketDistanceMap() {
        super(NONE, 16, 256);
        this.levels.defaultReturnValue(NONE);
    }

    @Override
    protected int getLevelFromSource(long pos) {
        return lowest(this.tickets.get(pos));
    }

    @Override
    protected int getLevel(long pos) {
        return this.levels.get(pos);
    }

    @Override
    protected void setLevel(long pos, int level) {
        if (level > FULL) {
            this.levels.remove(pos);
        } else {
            this.levels.put(pos, level);
        }
    }

    private static int lowest(SortedArraySet<Ticket<?>> set) {
        return set == null || set.isEmpty() ? Integer.MAX_VALUE : set.first().getTicketLevel();
    }

    void addTicket(long pos, Ticket<?> ticket) {
        if (ticket.getType() == PlayerNoTickDistanceMap.TICKET) {
            return;
        }
        SortedArraySet<Ticket<?>> set = this.tickets.computeIfAbsent(pos, unused -> SortedArraySet.create(4));
        int before = lowest(set);
        set.add(ticket);
        if (ticket.getTicketLevel() < before) {
            this.update(pos, ticket.getTicketLevel(), true);
        }
    }

    void removeTicket(long pos, Ticket<?> ticket) {
        SortedArraySet<Ticket<?>> set = this.tickets.get(pos);
        if (ticket.getType() == PlayerNoTickDistanceMap.TICKET || set == null) {
            return;
        }
        set.remove(ticket);
        if (set.isEmpty()) {
            this.tickets.remove(pos);
        }
        this.update(pos, lowest(set), false);
    }

    void purge(long age) {
        ObjectIterator<Long2ObjectMap.Entry<SortedArraySet<Ticket<?>>>> it = this.tickets.long2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            Long2ObjectMap.Entry<SortedArraySet<Ticket<?>>> entry = it.next();
            SortedArraySet<Ticket<?>> set = entry.getValue();
            if (set.removeIf(ticket -> ((TicketAccessor) (Object) ticket).eriperf$timedOut(age))) {
                this.update(entry.getLongKey(), lowest(set), false);
            }
            if (set.isEmpty()) {
                it.remove();
            }
        }
    }

    boolean update() {
        return this.runUpdates(Integer.MAX_VALUE) != Integer.MAX_VALUE;
    }

    LongSet chunks() {
        return this.levels.keySet();
    }
}
