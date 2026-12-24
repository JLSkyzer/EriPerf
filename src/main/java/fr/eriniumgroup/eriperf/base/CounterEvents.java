package fr.eriniumgroup.eriperf.base;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Feeds the counters from Forge's events, server side only, and runs the watchdog while a server runs. */
public final class CounterEvents {
    private static final Set<ChunkAccess> FROM_DISK = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));
    private static Watchdog watchdog;
    private static long tickStart;

    private CounterEvents() {
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Monitor.COUNTERS.loaded(event.isNewChunk(), System.nanoTime());
        if (!event.isNewChunk()) {
            FROM_DISK.add(event.getChunk());
        }
    }

    @SubscribeEvent
    public static void onChunkSave(ChunkDataEvent.Save event) {
        countSave(event.getChunk());
    }

    public static void countSave(ChunkAccess chunk) {
        Monitor.COUNTERS.saved(FROM_DISK.contains(chunk));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
        } else if (tickStart != 0) {
            Monitor.COUNTERS.tick(System.nanoTime() - tickStart);
        }
    }

    @SubscribeEvent
    public static void onServerStart(ServerAboutToStartEvent event) {
        // In single player another world may have run before in the same game.
        Monitor.COUNTERS.clear();
        Monitor.EVENTS.clear();
        FROM_DISK.clear();
        tickStart = 0;
        watchdog = Watchdog.start(Settings.get().stallSeconds(),
                FMLEnvironment.dist.isClient() ? ClientPause::isPaused : () -> false);
    }

    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        if (watchdog != null) {
            watchdog.stop();
            watchdog = null;
        }
    }
}
