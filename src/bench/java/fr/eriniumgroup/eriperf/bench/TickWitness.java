package fr.eriniumgroup.eriperf.bench;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Témoin de ce qui tick selon la façon dont un chunk est demandé ({@code bench.mode=tickets}, serveur dédié), comme
 * dans le jeu seul : un ticket simple charge sans faire ticker, un ticket de région ou un chunk forcé fait ticker.
 * Une entité posée dans chaque chunk compte ses propres ticks. Chaque cas sort en « [BENCH] tickets: », suivi de
 * OK ou ECHEC.
 */
final class TickWitness {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("eriperfbench_tickets", Comparator.comparingLong(ChunkPos::toLong));
    /** Ticks avant de poser les entités, puis avant de les relever. */
    private static final int SETTLE = 100;
    private static final int WATCH = 100;

    private record Case(String name, ChunkPos pos, boolean ticks) {
    }

    private final Case forced = new Case("chunk force", new ChunkPos(400, 520), true);
    private final Case region = new Case("addRegionTicket niveau 30", new ChunkPos(400, 480), true);
    private final Case plain29 = new Case("addTicket niveau 29", new ChunkPos(400, 400), false);
    private final Case plain32 = new Case("addTicket niveau 32", new ChunkPos(400, 440), false);
    private final List<Case> cases = List.of(plain29, plain32, region, forced);
    private final List<ArmorStand> stands = new ArrayList<>();
    private int ticks;

    static void start() {
        MinecraftForge.EVENT_BUS.addListener(new TickWitness()::tick);
    }

    private void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        ticks++;
        if (ticks == 1) {
            ask(level);
        } else if (ticks == SETTLE) {
            cases.forEach(chunk -> stands.add(stand(level, chunk.pos())));
        } else if (ticks == SETTLE + WATCH) {
            report(level);
            release(level);
            server.halt(false);
        }
    }

    private void ask(ServerLevel level) {
        ServerChunkCache cache = level.getChunkSource();
        DistanceManager distances = distancesOf(cache);
        distances.addTicket(TICKET, plain29.pos(), 29, plain29.pos());
        distances.addTicket(TICKET, plain32.pos(), 32, plain32.pos());
        cache.addRegionTicket(TICKET, region.pos(), 3, region.pos());
        level.setChunkForced(forced.pos().x, forced.pos().z, true);
    }

    private void release(ServerLevel level) {
        ServerChunkCache cache = level.getChunkSource();
        DistanceManager distances = distancesOf(cache);
        distances.removeTicket(TICKET, plain29.pos(), 29, plain29.pos());
        distances.removeTicket(TICKET, plain32.pos(), 32, plain32.pos());
        cache.removeRegionTicket(TICKET, region.pos(), 3, region.pos());
        level.setChunkForced(forced.pos().x, forced.pos().z, false);
        stands.forEach(ArmorStand::discard);
    }

    private static ArmorStand stand(ServerLevel level, ChunkPos pos) {
        BlockPos block = pos.getMiddleBlockPosition(200);
        ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, level);
        stand.setPos(block.getX(), block.getY(), block.getZ());
        stand.setNoGravity(true);
        level.addFreshEntity(stand);
        return stand;
    }

    private void report(ServerLevel level) {
        int passed = 0;
        for (int i = 0; i < cases.size(); i++) {
            Case chunk = cases.get(i);
            BlockPos block = chunk.pos().getMiddleBlockPosition(200);
            boolean loaded = level.getChunkSource().getChunkNow(chunk.pos().x, chunk.pos().z) != null;
            boolean entities = level.isPositionEntityTicking(block);
            boolean blocks = level.shouldTickBlocksAt(ChunkPos.asLong(block));
            int counted = stands.get(i).tickCount;
            boolean ok = loaded && entities == chunk.ticks() && blocks == chunk.ticks()
                    && (counted > 0) == chunk.ticks();
            passed += ok ? 1 : 0;
            LOGGER.info("[BENCH] tickets: {} : charge {}, entites {}, blocs {}, ticks de l'entite {} : {}",
                    chunk.name(), loaded, entities, blocks, counted, ok ? "OK" : "ECHEC");
        }
        LOGGER.info("[BENCH] tickets: bilan {}/{} OK", passed, cases.size());
    }

    /** Le champ est privé et n'a pas d'accesseur public : trouvé par son type. */
    private static DistanceManager distancesOf(ServerChunkCache cache) {
        for (Field field : ServerChunkCache.class.getDeclaredFields()) {
            if (field.getType() == DistanceManager.class) {
                try {
                    field.setAccessible(true);
                    return (DistanceManager) field.get(cache);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        throw new IllegalStateException("ServerChunkCache sans DistanceManager");
    }
}
