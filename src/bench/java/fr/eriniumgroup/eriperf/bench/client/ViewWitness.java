package fr.eriniumgroup.eriperf.bench.client;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import org.slf4j.Logger;

import java.util.Comparator;
import java.util.function.BooleanSupplier;

/**
 * Témoin de la distance de vue sans ticks, en solo ({@code bench.mode=view}) : ce que le joueur reçoit, ce qui tick,
 * les blocs changés au loin, les chunks forcés, une téléportation et un changement de distance, puis des images pour
 * une vidéo. Chaque constat sort en « [BENCH] vue: ».
 */
public final class ViewWitness {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TicketType<ChunkPos> FORCED_TICKS =
            TicketType.create("eriperfbench_view", Comparator.comparingLong(ChunkPos::toLong));
    /** Sans nouveau chunk pendant ce nombre de ticks, la vue est chargée. */
    private static final int QUIET = 200;
    private static final int LIMIT = 12_000;

    private final Long2IntOpenHashMap watched = new Long2IntOpenHashMap();
    private long watches;
    private long again;
    private long unwatchUnknown;
    private int step;
    private int initialView;
    private int ticks;
    private int lastWatch;
    private BlockPos gold;
    private ChunkPos forced;
    private ChunkPos forceLoaded;
    private volatile boolean finished;
    private volatile boolean filming;
    private int frame;
    private long nextFrame;
    private static volatile String label = "";

    public static BooleanSupplier start() {
        ViewWitness witness = new ViewWitness();
        MinecraftForge.EVENT_BUS.addListener(witness::watch);
        MinecraftForge.EVENT_BUS.addListener(witness::unwatch);
        MinecraftForge.EVENT_BUS.addListener(witness::tick);
        MinecraftForge.EVENT_BUS.addListener(witness::render);
        return () -> witness.finished;
    }

    private void watch(ChunkWatchEvent.Watch event) {
        watches++;
        lastWatch = ticks;
        if (watched.addTo(event.getPos().toLong(), 1) > 0) {
            again++;
        }
    }

    private void unwatch(ChunkWatchEvent.UnWatch event) {
        if (watched.remove(event.getPos().toLong()) == 0) {
            unwatchUnknown++;
        }
    }

    private boolean quiet() {
        return ticks - lastWatch >= QUIET || ticks >= LIMIT;
    }

    private void next() {
        step++;
        ticks = 0;
        lastWatch = 0;
    }

    private void tick(TickEvent.ServerTickEvent event) {
        MinecraftServer server = event.getServer();
        if (event.phase != TickEvent.Phase.END || finished || server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        ServerLevel level = player.serverLevel();
        ChunkPos center = player.chunkPosition();
        int view = server.getPlayerList().getViewDistance();
        int simulation = server.getPlayerList().getSimulationDistance();
        ticks++;
        switch (step) {
            case 0 -> {
                if (ticks > 100 && quiet()) {
                    initialView = view;
                    report("chargement", level, center, view, simulation);
                    ticking("proche", level, new ChunkPos(center.x + 2, center.z));
                    ticking("au-dela de la simulation", level, new ChunkPos(center.x + simulation + 4, center.z));
                    ticking("bord de la vue", level, new ChunkPos(center.x + view - 1, center.z));
                    gold = new BlockPos((center.x + view - 3) * 16 + 8, 200, center.z * 16 + 8);
                    level.setBlock(gold, Blocks.GOLD_BLOCK.defaultBlockState(), 3);
                    forced = new ChunkPos(center.x, center.z + view + 40);
                    level.getChunkSource().addRegionTicket(FORCED_TICKS, forced, 2, forced, true);
                    forceLoaded = new ChunkPos(center.x, center.z - view - 40);
                    level.setChunkForced(forceLoaded.x, forceLoaded.z, true);
                    next();
                }
            }
            case 1 -> {
                if (ticks == 300) {
                    light(level, center, simulation);
                    client("bloc pose au loin", () -> Minecraft.getInstance().level.getBlockState(gold).is(Blocks.GOLD_BLOCK));
                    client("chunks chez le client", () -> Minecraft.getInstance().level.getChunkSource().getLoadedChunksCount());
                    client("distance de rendu des options", () -> Minecraft.getInstance().options.renderDistance().get());
                    ticking("ticket a ticks forces", level, forced);
                    ticking("/forceload", level, forceLoaded);
                    level.getChunkSource().removeRegionTicket(FORCED_TICKS, forced, 2, forced, true);
                    level.setChunkForced(forceLoaded.x, forceLoaded.z, false);
                    player.setGameMode(GameType.SPECTATOR);
                    player.teleportTo(level, 6000, 200, 6000, 0, 10);
                    next();
                }
            }
            case 2 -> {
                if (ticks > 100 && quiet()) {
                    report("apres teleportation", level, center, view, simulation);
                    // Plus courte que la simulation : rien ne doit ticker plus loin que la vue.
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.renderDistance().set(4));
                    next();
                }
            }
            case 3 -> {
                if (ticks > 100 && quiet()) {
                    report("vue reduite", level, center, view, simulation);
                    ticking("au-dela d'une vue plus courte que la simulation",
                            level, new ChunkPos(center.x + simulation, center.z));
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().options.renderDistance().set(initialView));
                    next();
                }
            }
            case 4 -> {
                if (ticks > 100 && quiet()) {
                    report("vue retablie", level, center, view, simulation);
                    filming = true;
                    next();
                }
            }
            case 5 -> {
                // Une image lisible : en plein jour, sans nuages, et toujours au même endroit.
                if (ticks == 1) {
                    level.setDayTime(6000);
                    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                    level.setWeatherParameters(100_000, 0, false, false);
                    view(12);
                }
                float yaw = ticks * 0.25f;
                player.connection.teleport(player.getX(), 150, player.getZ(), yaw, 12);
                // La distance du jeu seul par défaut, puis son maximum, puis au-delà.
                if (ticks == 200) {
                    filming = true;
                } else if (ticks == 320) {
                    view(32);
                } else if (ticks == 640) {
                    view(48);
                } else if (ticks >= 1340) {
                    filming = false;
                    report("fin du film", level, center, view, simulation);
                    // Le monde se ferme pendant qu'un chargement est en cours : l'arrêt doit aboutir.
                    player.teleportTo(level, 12000, 200, -9000, 0, 10);
                    next();
                }
            }
            case 6 -> {
                if (ticks == 40) {
                    finished = true;
                }
            }
            default -> { }
        }
    }

    private void report(String when, ServerLevel level, ChunkPos center, int view, int simulation) {
        LongOpenHashSet expected = new LongOpenHashSet();
        int missing = 0;
        int missingAtEdge = 0;
        for (int dx = -view - 2; dx <= view + 2; dx++) {
            for (int dz = -view - 2; dz <= view + 2; dz++) {
                if (!ChunkMap.isChunkInRange(center.x + dx, center.z + dz, center.x, center.z, view)) {
                    continue;
                }
                long pos = ChunkPos.asLong(center.x + dx, center.z + dz);
                expected.add(pos);
                if (!watched.containsKey(pos)) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) > view) {
                        missingAtEdge++;
                    } else {
                        missing++;
                    }
                }
            }
        }
        long outside = watched.keySet().longStream().filter(pos -> !expected.contains(pos)).count();
        LOGGER.info("[BENCH] vue: {} : vue {}, simulation {}, attendus par le jeu {}, surveilles {}, manquants {}, "
                        + "manquants a la bordure view+1 {}, hors portee {}, Watch {}, Watch en double {}, "
                        + "UnWatch sans Watch {}, apres {} ticks",
                when, view, simulation, expected.size(), watched.size(), missing, missingAtEdge, outside, watches, again,
                unwatchUnknown, ticks);
    }

    /** La lumiere du client, comparee a celle du serveur sur les bords des chunks, la ou un voisin peut la changer. */
    private void light(ServerLevel level, ChunkPos center, int simulation) {
        LongArrayList positions = new LongArrayList();
        IntArrayList expected = new IntArrayList();
        for (long key : watched.keySet().toLongArray()) {
            ChunkPos chunk = new ChunkPos(key);
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) {
                continue;
            }
            for (int x = 0; x < 16; x += 15) {
                for (int z = 0; z < 16; z += 5) {
                    for (Heightmap.Types type : new Heightmap.Types[] {
                            Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR}) {
                        int bx = chunk.getMinBlockX() + x;
                        int bz = chunk.getMinBlockZ() + z;
                        BlockPos pos = new BlockPos(bx, level.getHeight(type, bx, bz), bz);
                        positions.add(pos.asLong());
                        expected.add(level.getBrightness(LightLayer.SKY, pos) << 4
                                | level.getBrightness(LightLayer.BLOCK, pos));
                    }
                }
            }
        }
        Minecraft.getInstance().execute(() -> {
            int sky = 0;
            int block = 0;
            int near = 0;
            StringBuilder examples = new StringBuilder();
            for (int i = 0; i < positions.size(); i++) {
                BlockPos pos = BlockPos.of(positions.getLong(i));
                int server = expected.getInt(i);
                int seenSky = Minecraft.getInstance().level.getBrightness(LightLayer.SKY, pos);
                int seenBlock = Minecraft.getInstance().level.getBrightness(LightLayer.BLOCK, pos);
                if (seenSky == server >> 4 && seenBlock == (server & 15)) {
                    continue;
                }
                if (seenSky != server >> 4) {
                    sky++;
                }
                if (seenBlock != (server & 15)) {
                    block++;
                }
                int dx = Math.abs((pos.getX() >> 4) - center.x);
                int dz = Math.abs((pos.getZ() >> 4) - center.z);
                if (Math.max(dx, dz) <= simulation) {
                    near++;
                }
                if (examples.length() < 300) {
                    examples.append(" ").append(pos.toShortString()).append(" serveur ").append(server >> 4)
                            .append("/").append(server & 15).append(" client ").append(seenSky).append("/")
                            .append(seenBlock).append(";");
                }
            }
            LOGGER.info("[BENCH] vue: lumiere : {} points, ciel different {}, blocs different {}, dont proches {} :{}",
                    positions.size(), sky, block, near, examples);
        });
    }

    private static void ticking(String what, ServerLevel level, ChunkPos pos) {
        BlockPos block = pos.getMiddleBlockPosition(100);
        LOGGER.info("[BENCH] vue: tick {} ({}) : charge {}, entites {}, blocs {}", what, pos,
                level.getChunkSource().getChunkNow(pos.x, pos.z) != null, level.isPositionEntityTicking(block),
                level.shouldTickBlocksAt(block));
    }

    /** Change la distance de rendu comme le ferait le joueur, et l'écrit à l'écran. */
    private static void view(int distance) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            mc.options.cloudStatus().set(CloudStatus.OFF);
            mc.options.renderDistance().set(distance);
            label = "Distance de rendu : " + distance;
        });
    }

    private static void client(String what, java.util.function.Supplier<Object> value) {
        Minecraft.getInstance().execute(() -> LOGGER.info("[BENCH] vue: {} : {}", what, value.get()));
    }

    private void render(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !filming || System.nanoTime() < nextFrame) {
            return;
        }
        nextFrame = System.nanoTime() + 100_000_000L;
        Minecraft mc = Minecraft.getInstance();
        mc.gui.setOverlayMessage(Component.literal(label), false);
        Screenshot.grab(mc.gameDirectory, String.format("e8_%05d.png", frame++), mc.getMainRenderTarget(), message -> {
        });
    }
}
