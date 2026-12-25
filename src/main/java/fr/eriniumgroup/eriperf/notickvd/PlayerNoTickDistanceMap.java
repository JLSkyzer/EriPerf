/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.notickvd;

import fr.eriniumgroup.eriperf.base.LoadingPace;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.threading.worldgen.DynamicPriorityQueue;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The chunks within the view distance of a player, nearest first. Each gets a ticket for a complete chunk that does
 * not tick, a few at a time so that the nearest come first. Only the no-tick thread calls in.
 */
final class PlayerNoTickDistanceMap extends net.minecraft.server.level.ChunkTracker {
    static final TicketType<ChunkPos> TICKET =
            TicketType.create("eriperf_no_tick_vd", Comparator.comparingLong(ChunkPos::toLong));
    private static final int LEVELS = 251;
    /** A player's chunk has the level {@code FARTHEST - viewDistance}; past {@code FARTHEST} there is no ticket. */
    private static final int FARTHEST = 249;

    private final LongSet sources = new LongOpenHashSet();
    private final Long2IntOpenHashMap distance = new Long2IntOpenHashMap();
    private final DynamicPriorityQueue<ChunkPos> toAdd = new DynamicPriorityQueue<>(LEVELS);
    private final LongOpenHashSet toRemove = new LongOpenHashSet();
    private final LongOpenHashSet ticketed = new LongOpenHashSet();
    private final Set<CompletableFuture<Void>> loading = new ReferenceOpenHashSet<>();

    private final DistanceManager distanceManager;
    private final NoTickSystem system;
    private int viewDistance = 12;
    private boolean updatedSinceLast;

    PlayerNoTickDistanceMap(DistanceManager distanceManager, NoTickSystem system) {
        super(LEVELS, 16, 256);
        this.distanceManager = distanceManager;
        this.system = system;
        this.distance.defaultReturnValue(LEVELS);
    }

    @Override
    protected int getLevelFromSource(long pos) {
        return this.sources.contains(pos) ? FARTHEST - this.viewDistance : Integer.MAX_VALUE;
    }

    @Override
    protected int getLevel(long pos) {
        return this.distance.get(pos);
    }

    @Override
    protected void setLevel(long pos, int level) {
        if (level > FARTHEST) {
            if (this.distance.containsKey(pos)) {
                this.toRemove.add(pos);
                this.toAdd.remove(new ChunkPos(pos));
                this.distance.remove(pos);
            }
            return;
        }
        if (!this.distance.containsKey(pos)) {
            this.toRemove.remove(pos);
            this.toAdd.enqueue(new ChunkPos(pos), level);
        }
        this.toAdd.changePriority(new ChunkPos(pos), level);
        this.distance.put(pos, level);
    }

    void addSource(long pos) {
        this.sources.add(pos);
        this.update(pos, FARTHEST - this.viewDistance, true);
    }

    void removeSource(long pos) {
        this.sources.remove(pos);
        this.update(pos, Integer.MAX_VALUE, false);
    }

    void setViewDistance(int viewDistance) {
        // One ring more than asked, as the game sends: the client only draws a chunk whose neighbours it has.
        this.viewDistance = Mth.clamp(viewDistance + 1, 3, FARTHEST);
        for (long pos : new LongArrayList(this.sources)) {
            removeSource(pos);
            addSource(pos);
        }
    }

    boolean update() {
        return this.runUpdates(Integer.MAX_VALUE) != Integer.MAX_VALUE;
    }

    LongSet chunks() {
        return this.ticketed;
    }

    boolean runPendingTicketUpdates() {
        boolean now = applyTicketUpdates();
        boolean earlier = this.updatedSinceLast;
        this.updatedSinceLast = false;
        return now || earlier;
    }

    private boolean applyTicketUpdates() {
        boolean changed = false;
        for (LongIterator it = this.toRemove.iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            if (this.ticketed.remove(pos)) {
                removeTicket(new ChunkPos(pos));
                changed = true;
            }
        }
        this.toRemove.clear();
        this.loading.removeIf(CompletableFuture::isDone);
        while (this.loading.size() < Settings.get().noTickMaxConcurrentChunkLoads()) {
            // The pace is asked again at the next tick.
            if (!LoadingPace.players().ready()) {
                break;
            }
            ChunkPos pos = this.toAdd.dequeue();
            if (pos == null) {
                break;
            }
            if (this.ticketed.add(pos.toLong())) {
                LoadingPace.players().take();
                load(pos);
                changed = true;
            }
        }
        return changed;
    }

    private void removeTicket(ChunkPos pos) {
        int level = ChunkLevel.byStatus(FullChunkStatus.FULL);
        this.system.beforeTicketTicks.add(() -> this.distanceManager.removeTicket(TICKET, pos, level, pos));
    }

    private void load(ChunkPos pos) {
        int level = ChunkLevel.byStatus(FullChunkStatus.FULL);
        CompletableFuture<Void> ticket = CompletableFuture.runAsync(
                () -> this.distanceManager.addTicket(TICKET, pos, level, pos), this.system.beforeTicketTicks::add);
        CompletableFuture<Void> loaded = ticket.thenComposeAsync(unused -> {
            ChunkHolder holder = this.system.holder(pos.toLong());
            return holder == null ? CompletableFuture.completedFuture(null)
                    : holder.getFullChunkFuture().handle((chunk, failure) -> null);
        }, this.system.afterTicketTicks::add);
        this.loading.add(loaded);
        loaded.whenCompleteAsync((unused, failure) -> {
            this.loading.remove(loaded);
            if (applyTicketUpdates()) {
                this.updatedSinceLast = true;
            }
        }, NoTickSystem.SCHEDULER);
    }
}
