package fr.eriniumgroup.eriperf.bench.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.bench.Frames;
import fr.eriniumgroup.eriperf.bench.Measure;
import fr.eriniumgroup.eriperf.bench.Route;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Joueur qui se déplace, en solo ({@code bench.mode=walk}) : en spectateur, il reste sur place, vole vite, plus vite,
 * puis saute loin, comme avec des élytres et une téléportation. Le client bouge lui-même son joueur, comme en jeu.
 * Chaque étape sort une ligne dans bench-results.jsonl : images par seconde, ticks du serveur, colonnes absentes
 * autour du joueur. Avec {@code bench.film}, le jeu enregistre aussi dix images par seconde de chaque étape, à midi et
 * sans nuages ; les vitesses d'un passage filmé ne se comparent pas à celles d'un passage ordinaire.
 */
public final class WalkWitness {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final double ALTITUDE = 180;
    private static final float EAST = -90;
    private static final float DOWN = 25;
    /** Ticks de suite avec la vue complète avant de commencer. */
    private static final int SETTLE_TICKS = 40;
    private static final int SETTLE_LIMIT = 2400;
    /** Une minute de plus avant de mesurer : le JIT compile encore et les chunks neufs s'écrivent. */
    private static final int WARM_TICKS = 1200;
    private static final List<Route.Leg> LEGS = List.of(
            new Route.Leg("repos", 600, 0, 0),
            new Route.Leg("vol32", 900, 1.6, 0),
            new Route.Leg("vol100", 400, 5.0, 0),
            new Route.Leg("arrivee", 1200, 0, 4000),
            // De nouveau immobile, après tout le trajet : le coût à l'arrêt, bien chaud.
            new Route.Leg("repos2", 600, 0, 0));

    private static final boolean FILM = Boolean.getBoolean("bench.film");
    private static final long FILM_PERIOD = 100_000_000L;

    private final Frames frames;
    private final Route route = new Route(LEGS);
    /** Durées des ticks du serveur de l'étape ; écrites par le fil du serveur. */
    private final List<Double> tickMs = new ArrayList<>();
    private final List<Double> systemLoad = new ArrayList<>();
    private final List<Double> processLoad = new ArrayList<>();
    private long tickStart;
    private boolean placed;
    private boolean measuring;
    private int warm = -1;
    private volatile boolean finished;
    private int waited;
    private int complete;

    private long legStart;
    private long cpu0;
    private long gcCount0;
    private long gcTime0;
    private long heapMax;
    private int ticks;
    private double missingSum;
    private double missingMax;
    private long sectionSum;
    private double targetZ;
    /** Étape dont les images sont enregistrées, ou {@code null}. */
    private String filmed;
    private long nextImage;

    private WalkWitness(Frames frames) {
        this.frames = frames;
    }

    public static BooleanSupplier start(Frames frames) {
        WalkWitness witness = new WalkWitness(frames);
        MinecraftForge.EVENT_BUS.addListener(witness::clientTick);
        MinecraftForge.EVENT_BUS.addListener(witness::serverTick);
        if (FILM) {
            MinecraftForge.EVENT_BUS.addListener(witness::renderTick);
        }
        Thread load = new Thread(witness::watchLoad, "eriperfbench-charge");
        load.setDaemon(true);
        load.start();
        return () -> witness.finished;
    }

    private void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
        } else {
            synchronized (tickMs) {
                tickMs.add((System.nanoTime() - tickStart) / 1e6);
            }
        }
    }

    private void clientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (event.phase != TickEvent.Phase.START || finished || server == null || mc.player == null || mc.level == null
                || mc.screen != null) {
            return;
        }
        if (!placed) {
            placed = true;
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                player.setGameMode(GameType.SPECTATOR);
                // Toujours le même départ : sur un monde relancé, le joueur est resté au bout du trajet précédent.
                ServerLevel level = player.serverLevel();
                BlockPos spawn = level.getSharedSpawnPos();
                player.teleportTo(level, spawn.getX(), ALTITUDE, spawn.getZ(), EAST, DOWN);
                if (FILM) {
                    level.setDayTime(6000);
                    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
                    level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
                    level.setWeatherParameters(1_000_000, 0, false, false);
                }
            });
            if (FILM) {
                mc.options.cloudStatus().set(CloudStatus.OFF);
            }
            return;
        }
        mc.player.setYRot(EAST);
        mc.player.setXRot(DOWN);
        mc.player.getAbilities().flying = true;
        if (!measuring) {
            complete = viewComplete(mc) && mc.player.getY() > ALTITUDE - 1 ? complete + 1 : 0;
            if (warm < 0 && (++waited >= SETTLE_LIMIT || complete >= SETTLE_TICKS)) {
                warm = 0;
                log("vue chargee apres " + waited + " ticks, distance=" + mc.options.getEffectiveRenderDistance()
                        + " colonnes absentes=" + view(mc).missing() + " dessinee=" + mc.levelRenderer.hasRenderedAllChunks()
                        + " depart x=" + (int) mc.player.getX() + " z=" + (int) mc.player.getZ());
            }
            measuring = warm >= 0 && ++warm > WARM_TICKS;
            return;
        }
        if (route.done()) {
            finished = true;
            log("FIN");
            return;
        }
        Route.Leg leg = route.leg();
        if (route.starting()) {
            begin(mc, server, leg);
        }
        mc.player.setDeltaMovement(leg.speed(), 0, 0);
        sample(mc);
        boolean ended = route.tick();
        // Après le saut : finie dès que la vue est là et dessinée.
        if (!ended && leg.jump() != 0 && Math.abs(mc.player.getZ() - targetZ) < 16 && viewComplete(mc)) {
            route.endLeg();
            ended = true;
        }
        if (ended) {
            record(mc, leg);
        }
    }

    private void begin(Minecraft mc, MinecraftServer server, Route.Leg leg) {
        synchronized (tickMs) {
            tickMs.clear();
        }
        ticks = 0;
        missingSum = 0;
        missingMax = 0;
        sectionSum = 0;
        synchronized (systemLoad) {
            systemLoad.clear();
            processLoad.clear();
            heapMax = 0;
        }
        gcCount0 = gcCount();
        gcTime0 = gcTime();
        cpu0 = os().getProcessCpuTime();
        legStart = System.nanoTime();
        frames.begin();
        filmed = leg.name();
        log("debut " + leg.name() + " x=" + (int) mc.player.getX() + " z=" + (int) mc.player.getZ());
        if (leg.jump() != 0) {
            targetZ = mc.player.getZ() + leg.jump();
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                player.teleportTo(player.serverLevel(), player.getX(), ALTITUDE, player.getZ() + leg.jump(), EAST, DOWN);
            });
        }
    }

    /** Le nom de l'image donne l'étape et les millisecondes depuis son début : le montage s'y cale. */
    private void renderTick(TickEvent.RenderTickEvent event) {
        long now = System.nanoTime();
        if (event.phase != TickEvent.Phase.END || filmed == null || now < nextImage) {
            return;
        }
        nextImage = now + FILM_PERIOD;
        Minecraft mc = Minecraft.getInstance();
        String name = String.format("film-%s-%s-%06d.png", System.getProperty("bench.tag", "walk"), filmed,
                (now - legStart) / 1_000_000);
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), message -> {
        });
    }

    private void sample(Minecraft mc) {
        Route.View view = view(mc);
        double missing = 100.0 * view.missing() / view.expected();
        missingSum += missing;
        missingMax = Math.max(missingMax, missing);
        sectionSum += mc.levelRenderer.countRenderedChunks();
        ticks++;
    }

    /**
     * Une fois par seconde, sur un fil à part : sous Windows ces relevés sont lents, et sur le fil de rendu
     * ils allongeaient une image à chaque fois.
     */
    private void watchLoad() {
        while (!finished) {
            double system = os().getCpuLoad();
            double process = os().getProcessCpuLoad();
            long heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
            synchronized (systemLoad) {
                systemLoad.add(system);
                processLoad.add(process);
                heapMax = Math.max(heapMax, heap);
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Les colonnes que le jeu envoie, bord exclu : la plus lointaine arrive et part à chaque pas. */
    private static Route.View view(Minecraft mc) {
        ChunkPos center = mc.player.chunkPosition();
        int radius = mc.options.getEffectiveRenderDistance() - 1;
        return Route.view(center.x, center.z, radius,
                (x, z) -> ChunkMap.isChunkInRange(x, z, center.x, center.z, radius),
                (x, z) -> mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null);
    }

    private static boolean viewComplete(Minecraft mc) {
        return view(mc).missing() == 0 && mc.levelRenderer.hasRenderedAllChunks();
    }

    private void record(Minecraft mc, Route.Leg leg) {
        Frames.Fps fps = frames.end();
        filmed = null;
        double seconds = (System.nanoTime() - legStart) / 1e9;
        double cpu = (os().getProcessCpuTime() - cpu0) / 1e9;
        double[] sorted;
        synchronized (tickMs) {
            sorted = tickMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        }
        JsonObject line = new JsonObject();
        line.addProperty("id", System.getProperty("bench.id", "manuel"));
        line.addProperty("tag", System.getProperty("bench.tag", "walk"));
        line.addProperty("mode", "walk");
        line.addProperty("cote", "solo");
        line.addProperty("monde", System.getProperty("bench.world.existed", "false").equals("true") ? "relu" : "neuf");
        line.addProperty("passe", leg.name());
        line.addProperty("mesuree", true);
        line.addProperty("secondes", round(seconds));
        line.addProperty("tickP95Ms", round(at(sorted, 0.95)));
        line.addProperty("tickMaxMs", round(at(sorted, 1.0)));
        line.addProperty("ticksServeur", sorted.length);
        line.addProperty("trousPct", round(ticks == 0 ? 0 : missingSum / ticks));
        line.addProperty("trousMaxPct", round(missingMax));
        line.addProperty("sections", ticks == 0 ? 0 : sectionSum / ticks);
        if (leg.jump() != 0) {
            // Le temps compte depuis la demande de saut ; « complete » dit si la vue est arrivée avant la fin.
            line.addProperty("vueCompleteS", round(seconds));
            line.addProperty("vueComplete", viewComplete(mc));
        }
        line.addProperty("coeursJvm", round(cpu / seconds));
        double system;
        double process;
        long heap;
        synchronized (systemLoad) {
            system = mean(systemLoad);
            process = mean(processLoad);
            heap = heapMax;
        }
        line.addProperty("chargeSysteme", round(system));
        line.addProperty("chargeJvm", round(process));
        JsonObject memory = new JsonObject();
        memory.addProperty("xmxMo", Runtime.getRuntime().maxMemory() / 1048576);
        memory.addProperty("tasMaxMo", heap / 1048576);
        memory.addProperty("gcNombre", gcCount() - gcCount0);
        memory.addProperty("gcMs", gcTime() - gcTime0);
        line.add("memoire", memory);
        line.add("fps", fps.toJson());

        JsonArray motives = new JsonArray();
        String foreign = Measure.foreignLoad(system, process, true);
        if (foreign != null) {
            motives.add(foreign);
        }
        if (fps.images() == 0) {
            motives.add("aucune image comptée");
        }
        line.addProperty("rejetee", motives.size() > 0);
        line.add("motifs", motives);
        try {
            Files.writeString(Path.of("bench-results.jsonl"), line + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        log("RESULTAT " + line);
    }

    private static double round(double value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static double at(double[] sorted, double q) {
        return sorted.length == 0 ? 0 : sorted[(int) Math.min(sorted.length - 1, q * sorted.length)];
    }

    private static double mean(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).filter(v -> v >= 0).average().orElse(-1);
    }

    private static com.sun.management.OperatingSystemMXBean os() {
        return (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    }

    private static long gcCount() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).sum();
    }

    private static long gcTime() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionTime).sum();
    }

    private static void log(String message) {
        LOGGER.info("[BENCH] {}", message);
    }
}
