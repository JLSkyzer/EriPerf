/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.notickvd;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongFunction;

/**
 * Keeps the chunks between the simulation distance and the view distance loaded without letting them tick. What is to
 * be loaded is worked out on a thread of its own; tickets are only added and removed on the server thread.
 */
public final class NoTickSystem {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf notickvd");
    /** One thread for every level: the distance maps are only touched from it. */
    static final ExecutorService SCHEDULER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "EriPerf no-tick");
        thread.setDaemon(true);
        return thread;
    });

    private final PlayerNoTickDistanceMap players;
    private final NormalTicketDistanceMap normal = new NormalTicketDistanceMap();
    private final Batches pending = new Batches();
    final Queue<Runnable> beforeTicketTicks = new ConcurrentLinkedQueue<>();
    final Queue<Runnable> afterTicketTicks = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean ticking = new AtomicBoolean();
    private volatile LongSet noTickOnly = LongSets.EMPTY_SET;
    private volatile long age;
    private volatile boolean purge;
    private volatile LongFunction<ChunkHolder> holders;

    public NoTickSystem(DistanceManager distanceManager) {
        this.players = new PlayerNoTickDistanceMap(distanceManager, this);
    }

    /** The server thread's: the chunk holders being worked on. */
    public void holders(LongFunction<ChunkHolder> holders) {
        this.holders = holders;
    }

    public ChunkHolder holder(long pos) {
        LongFunction<ChunkHolder> current = this.holders;
        return current == null ? null : current.apply(pos);
    }

    public void onTicketAdded(long pos, Ticket<?> ticket) {
        this.pending.add(() -> this.normal.addTicket(pos, ticket));
    }

    public void onTicketRemoved(long pos, Ticket<?> ticket) {
        this.pending.add(() -> this.normal.removeTicket(pos, ticket));
    }

    public void addPlayerSource(ChunkPos pos) {
        this.pending.add(() -> this.players.addSource(pos.toLong()));
    }

    public void removePlayerSource(ChunkPos pos) {
        this.pending.add(() -> this.players.removeSource(pos.toLong()));
    }

    public void setViewDistance(int viewDistance) {
        this.pending.add(() -> this.players.setViewDistance(viewDistance));
    }

    public void purge(long age) {
        this.age = age;
        this.purge = true;
    }

    public void beforeTicketTicks() {
        drain(this.beforeTicketTicks);
    }

    public void afterTicketTicks() {
        drain(this.afterTicketTicks);
    }

    /** Chunks loaded by this system alone: their entities do not tick. */
    public LongSet noTickOnlyChunks() {
        return this.noTickOnly;
    }

    /** The server thread's, once a tick. */
    public void tick() {
        this.pending.publish();
        work();
    }

    private void work() {
        if (!this.ticking.compareAndSet(false, true)) {
            return;
        }
        SCHEDULER.execute(() -> {
            boolean again = false;
            try {
                this.pending.runPublished(NoTickSystem::run);
                boolean ticketUpdates = false;
                if (this.purge) {
                    this.normal.purge(this.age);
                    ticketUpdates = this.players.runPendingTicketUpdates();
                }
                boolean normalUpdates = this.normal.update();
                boolean noTickUpdates = this.players.update();
                if (normalUpdates || noTickUpdates || ticketUpdates) {
                    snapshot();
                }
                again = normalUpdates || noTickUpdates;
            } catch (Throwable t) {
                LOGGER.error("Failed to work out the chunks beyond the simulation distance", t);
            } finally {
                this.ticking.set(false);
            }
            if (again || this.pending.hasPublished()) {
                work();
            }
        });
    }

    private void snapshot() {
        LongSet normalChunks = this.normal.chunks();
        LongSet only = new LongOpenHashSet();
        for (LongIterator it = this.players.chunks().iterator(); it.hasNext(); ) {
            long pos = it.nextLong();
            if (!normalChunks.contains(pos)) {
                only.add(pos);
            }
        }
        this.noTickOnly = LongSets.unmodifiable(only);
    }

    private static void drain(Queue<Runnable> queue) {
        for (Runnable task; (task = queue.poll()) != null; ) {
            run(task);
        }
    }

    private static void run(Runnable task) {
        try {
            task.run();
        } catch (Throwable t) {
            LOGGER.error("No-tick view distance task failed", t);
        }
    }
}
