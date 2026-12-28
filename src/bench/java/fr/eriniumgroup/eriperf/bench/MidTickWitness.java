package fr.eriniumgroup.eriperf.bench;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Témoin du temps que les tâches de chunk prennent pendant un tick ({@code bench.mode=midtick}, serveur dédié). La
 * file des tâches de chunk est tenue pleine de tâches de 1 ms et des porte-armures offrent autant d'occasions d'en
 * exécuter pendant le tick : avec l'intervalle entre deux tâches à 1 ns, seul un plafond par tick les arrête. Une
 * ligne « [BENCH] midtick: », suivie de OK ou ECHEC.
 */
final class MidTickWitness {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHUNK = 400;
    private static final int STANDS = 200;
    private static final int PENDING = 200;
    private static final int SETTLE = 100;
    private static final int FIRST = 120;
    private static final int WATCH = 20;
    private static final long TASK = 1_000_000L;
    /** Le plafond par défaut, 5 ms, la tâche commencée avant de l'atteindre, et une marge. */
    private static final long LIMIT = 8_000_000L;

    private final List<ArmorStand> stands = new ArrayList<>();
    private int ticks;
    private int pending;
    private boolean inTick;
    private int ran;
    private long spent;
    private int fewest = Integer.MAX_VALUE;
    private int most;
    private long longest;

    static void start() {
        MinecraftForge.EVENT_BUS.addListener(new MidTickWitness()::tick);
    }

    private void tick(TickEvent.ServerTickEvent event) {
        ServerLevel level = event.getServer().overworld();
        if (event.phase == TickEvent.Phase.START) {
            ticks++;
            if (ticks >= FIRST && ticks < FIRST + WATCH) {
                fill(level.getChunkSource());
                inTick = true;
                ran = 0;
                spent = 0;
            }
            return;
        }
        if (inTick) {
            inTick = false;
            fewest = Math.min(fewest, ran);
            most = Math.max(most, ran);
            longest = Math.max(longest, spent);
        }
        if (ticks == 1) {
            level.setChunkForced(CHUNK, CHUNK, true);
        } else if (ticks == SETTLE) {
            for (int i = 0; i < STANDS; i++) {
                stands.add(stand(level));
            }
        } else if (ticks == FIRST + WATCH) {
            boolean ok = fewest >= 1 && longest <= LIMIT;
            LOGGER.info("[BENCH] midtick: pendant un tick, de {} a {} taches, {} ms au plus ({} ticks) : {}",
                    fewest, most, String.format("%.1f", longest / 1e6), WATCH, ok ? "OK" : "ECHEC");
            level.setChunkForced(CHUNK, CHUNK, false);
            stands.forEach(ArmorStand::discard);
            event.getServer().halt(false);
        }
    }

    private void fill(ServerChunkCache cache) {
        BlockableEventLoop<Runnable> queue = queueOf(cache);
        while (pending < PENDING) {
            pending++;
            queue.tell(this::task);
        }
    }

    private void task() {
        long start = System.nanoTime();
        while (System.nanoTime() - start < TASK) {
            Thread.onSpinWait();
        }
        pending--;
        if (inTick) {
            ran++;
            spent += System.nanoTime() - start;
        }
    }

    private static ArmorStand stand(ServerLevel level) {
        BlockPos block = new BlockPos(CHUNK * 16 + 8, 200, CHUNK * 16 + 8);
        ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, level);
        stand.setPos(block.getX(), block.getY(), block.getZ());
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand;
    }

    /** La file des tâches de chunk du fil serveur : champ privé, trouvé par ce qu'il est. */
    @SuppressWarnings("unchecked")
    private static BlockableEventLoop<Runnable> queueOf(ServerChunkCache cache) {
        for (Field field : ServerChunkCache.class.getDeclaredFields()) {
            if (BlockableEventLoop.class.isAssignableFrom(field.getType())) {
                try {
                    field.setAccessible(true);
                    return (BlockableEventLoop<Runnable>) field.get(cache);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new IllegalStateException("ServerChunkCache sans file de tâches");
    }
}
