package fr.eriniumgroup.eriperf.bench;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.bench.client.SoloDriver;
import fr.eriniumgroup.eriperf.bench.client.ViewWitness;
import fr.eriniumgroup.eriperf.bench.client.WalkWitness;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * Mod d'essai, jamais livré : mène des rectangles de chunks à une étape par des tickets, chronomètre,
 * puis les décharge et écrit le monde. Réglé par les propriétés système {@code bench.*}. La même mesure
 * sert au serveur dédié et au serveur intégré d'un client ({@code bench.solo}, voir {@link SoloDriver}).
 */
@Mod(BenchMod.MODID)
public final class BenchMod {
    public static final String MODID = "eriperfbench";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create(MODID, Comparator.comparingLong(ChunkPos::toLong));
    /** Ticks sans sauvegarde avant de considérer le déchargement terminé. */
    private static final int QUIET_TICKS = 100;
    private static final int DRAIN_LIMIT_TICKS = 2400;

    private record Phase(String name, Order.Rect rect, boolean measured) {
        Phase(String name, int x0, int z0, int length, int width, boolean measured) {
            this(name, Order.Rect.of(x0, z0, length, width), measured);
        }
    }

    private record Arrival(long key, long nanos, boolean loaded) {}

    private enum State { SETTLE, RUN, DRAIN, DONE }

    private final String mode = System.getProperty("bench.mode", "gen");
    private final String tag = System.getProperty("bench.tag", mode);
    private final String runId = System.getProperty("bench.id", "manuel");
    /** Vrai pour comparer des mondes (tools/check-world.ps1) : la vitesse n'y compte pas, une charge extérieure ne l'invalide pas. */
    private final boolean tolerateLoad = Boolean.parseBoolean(System.getProperty("bench.tolerateload", "false"));
    private final int window = Integer.parseInt(System.getProperty("bench.window", "800").trim());
    private final Long orderSeed = parseSeed(System.getProperty("bench.order", ""));
    private final ChunkStatus snapshot = parseSnapshot(System.getProperty("bench.snapshot", "FULL"));
    private final ResourceKey<Level> dimension = parseDimension(System.getProperty("bench.dimension", "overworld"));

    private final List<Phase> phases;
    private int phaseIndex;
    private State state = State.SETTLE;
    private MinecraftServer server;
    private ServerLevel level;
    /** Serveur intégré d'un client : un joueur est là et le client rend des images. */
    private boolean solo;
    private int playerSince = -1;
    private int lastLoad;
    private final Frames frames = new Frames();
    private Frames.Fps fps;
    /** Lu par le fil du client : en solo, c'est lui qui ferme le monde. */
    private volatile boolean finished;
    private int ticksInState;
    private int baseline = -1;

    /** Dernière étape vue sur disque pour chaque chunk des passes, sur tout le lancement. */
    private final Map<Long, Integer> disk = new HashMap<>();
    private Measure measure;
    private long[] order;
    private int requested;
    private final LinkedHashSet<Long> pending = new LinkedHashSet<>();
    private final ArrayDeque<Long> held = new ArrayDeque<>();
    /** Fins de génération en CARVERS, remplies depuis les fils de génération. */
    private final ConcurrentLinkedQueue<Arrival> arrivals = new ConcurrentLinkedQueue<>();
    /**
     * Demandes en CARVERS : {@code getChunkFuture} appelé depuis le fil du serveur attend la fin du chunk,
     * depuis un autre fil il rend la main aussitôt.
     */
    private final ExecutorService requester = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, MODID + "-demandes");
        thread.setDaemon(true);
        return thread;
    });

    private JsonObject line;
    private String runState;
    private int lastSaveTick;
    private long t0;
    private long lastProgress;
    private long lastSample;
    private final Map<Long, Long> threadCpu = new HashMap<>();
    private final Map<String, Long> groupCpu = new TreeMap<>();
    private long processCpu0;
    private long gcCount0;
    private long gcTime0;
    private long heapMax;
    private final List<Double> systemLoad = new ArrayList<>();
    private final List<Double> processLoad = new ArrayList<>();
    private final Sampler sampler = new Sampler();
    private long tickStart;
    private final List<Double> tickMs = new ArrayList<>();

    public BenchMod() {
        if (window < 1) {
            throw new IllegalStateException("bench.window doit valoir au moins 1");
        }
        phases = phasesOf(mode);
        if (mode.equals("view")) {
            // Rien à mesurer : le témoin de la distance de vue mène le jeu, en solo seulement.
            if (FMLEnvironment.dist == Dist.CLIENT) {
                SoloDriver.start(frames, ViewWitness.start());
            }
            return;
        }
        if (mode.equals("walk")) {
            // Un joueur qui se déplace, mesuré côté client : pas de rectangles ni de tickets.
            if (FMLEnvironment.dist == Dist.CLIENT) {
                SoloDriver.start(frames, WalkWitness.start(frames));
            }
            return;
        }
        if (mode.equals("tickets")) {
            // Ce qui tick selon la façon dont un chunk est demandé : ni rectangles ni mesure.
            TickWitness.start();
            return;
        }
        if (mode.equals("midtick")) {
            // Le temps des tâches de chunk pendant les ticks : ni rectangles ni mesure.
            MidTickWitness.start();
            return;
        }
        sampler.start();
        registerAsEriPerfsOwn(() -> MinecraftForge.EVENT_BUS.register(this));
        if (Boolean.getBoolean("bench.witness")) {
            Witness.start();
        }
        // SoloDriver touche aux classes du client : il n'est chargé que là.
        if (FMLEnvironment.dist == Dist.CLIENT && Boolean.getBoolean("bench.solo")) {
            SoloDriver.start(frames, () -> finished);
        }
    }

    private static List<Phase> phasesOf(String mode) {
        Phase warmUp = new Phase("chauffe", -2000, -2000, 48, 48, false);
        Phase band1 = new Phase("bande1", 1000, 0, 240, 25, true);
        Phase band2 = new Phase("bande2", 1000, 600, 240, 25, true);
        Phase zone1 = new Phase("zone1", -1500, 0, 72, 72, true);
        Phase zone2 = new Phase("zone2", -1500, 600, 72, 72, true);
        return switch (mode) {
            case "gen" -> List.of(warmUp, band1, band2, zone1, zone2);
            // Carré équivalent à /chunky radius 1000 (127 x 127).
            case "square" -> List.of(warmUp, new Phase("carre127", 3000, 3000, 127, 127, true));
            case "window" -> List.of(warmUp, new Phase("zone64", -1500, 0, 64, 64, true));
            // Relit ce que « gen » a écrit dans le même monde.
            case "reload" -> {
                List<Phase> reload = new ArrayList<>();
                reload.add(warmUp);
                reload.add(new Phase("chauffe_zone1", zone1.rect(), false));
                for (int pass = 1; pass <= 2; pass++) {
                    for (Phase p : List.of(band1, band2, zone1, zone2)) {
                        reload.add(new Phase(p.name() + "_passe" + pass, p.rect(), true));
                    }
                }
                yield reload;
            }
            case "view", "walk", "tickets", "midtick" -> List.of();
            default -> throw new IllegalStateException("bench.mode inconnu : " + mode);
        };
    }

    private static Long parseSeed(String value) {
        return value.isBlank() ? null : Long.valueOf(value.trim());
    }

    private static ChunkStatus parseSnapshot(String value) {
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "FULL" -> ChunkStatus.FULL;
            case "CARVERS" -> ChunkStatus.CARVERS;
            default -> throw new IllegalStateException("bench.snapshot vaut CARVERS ou FULL, pas " + value);
        };
    }

    private static ResourceKey<Level> parseDimension(String value) {
        return switch (value.trim().replace("minecraft:", "")) {
            case "overworld" -> Level.OVERWORLD;
            case "nether", "the_nether" -> Level.NETHER;
            case "end", "the_end" -> Level.END;
            default -> throw new IllegalStateException("bench.dimension vaut overworld, the_nether ou the_end, pas " + value);
        };
    }

    private boolean full() {
        return snapshot == ChunkStatus.FULL;
    }

    /** Distance passée au ticket : 0 pour FULL, négative pour s'arrêter avant. */
    private int ticketDistance() {
        return -ChunkStatus.getDistance(snapshot);
    }

    @SubscribeEvent
    public void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        solo = !server.isDedicatedServer();
        level = server.getLevel(dimension);
        if (level == null) {
            throw new IllegalStateException("dimension absente : " + dimension.location());
        }
        log("serveur pret, mode=" + mode + " dimension=" + dimension.location() + " instantane=" + snapshot
                + " ordre=" + orderSeed + " fenetre=" + window + " coeurs=" + Runtime.getRuntime().availableProcessors()
                + " xmx=" + Runtime.getRuntime().maxMemory() / 1048576 + "Mo graine=" + level.getSeed()
                + " java=" + Runtime.version());
    }

    @SubscribeEvent
    public void onChunkLoad(ChunkEvent.Load event) {
        if (solo && state == State.SETTLE && event.getLevel() instanceof ServerLevel) {
            lastLoad = ticksInState;
        }
        if (state != State.RUN || !full() || event.getLevel() != level) {
            return;
        }
        long key = event.getChunk().getPos().toLong();
        if (pending.remove(key)) {
            complete(key, System.nanoTime());
        }
    }

    /** The bench only counts saves: EriPerf must not take it for a mod that needs every chunk written. */
    private static void registerAsEriPerfsOwn(Runnable registration) {
        if (!ModList.get().isLoaded("eriperf")) {
            registration.run();
            return;
        }
        try {
            Class.forName("fr.eriniumgroup.eriperf.rewrites.chunkserializer.SerializerGuard")
                    .getMethod("ownListeners", Runnable.class).invoke(null, registration);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("EriPerf is loaded without its save guard", e);
        }
    }

    @SubscribeEvent
    public void onDataLoad(ChunkDataEvent.Load event) {
        // Le niveau est nul pour un chunk relu : seule la dimension mesurée charge ces positions.
        if (measure != null && (event.getLevel() == null || event.getLevel() == level)) {
            measure.loadedFromDisk(event.getChunk().getPos().toLong(), statusOf(event.getData()));
        }
    }

    @SubscribeEvent
    public void onDataSave(ChunkDataEvent.Save event) {
        if (measure != null && event.getLevel() == level
                && measure.saved(event.getChunk().getPos().toLong(), statusOf(event.getData()))) {
            lastSaveTick = ticksInState;
        }
    }

    private static int statusOf(CompoundTag data) {
        return ChunkStatus.byName(data.getString("Status")).getIndex();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (server == null || state == State.DONE) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
            if (state == State.RUN) {
                drive();
            }
            return;
        }
        ticksInState++;
        switch (state) {
            case SETTLE -> settle();
            case RUN -> {
                tickMs.add((System.nanoTime() - tickStart) / 1e6);
                drive();
            }
            case DRAIN -> drain();
            default -> { }
        }
    }

    private void settle() {
        ServerChunkCache cache = level.getChunkSource();
        // Avant le premier relevé de base, laisser le joueur charger sa vue.
        if (solo && baseline < 0) {
            if (playerSince < 0 && !server.getPlayerList().getPlayers().isEmpty()) {
                playerSince = ticksInState;
            }
            if (!SoloStart.ready(ticksInState, playerSince, lastLoad)) {
                return;
            }
        }
        if (ticksInState < 100) {
            return;
        }
        int loaded = cache.getLoadedChunksCount();
        if (baseline < 0) {
            baseline = loaded;
        }
        if (loaded > baseline + 100 && ticksInState < DRAIN_LIMIT_TICKS) {
            return;
        }
        if (phaseIndex >= phases.size()) {
            state = State.DONE;
            server.saveEverything(true, true, true);
            log("FIN");
            if (solo) {
                finished = true;
            } else {
                server.halt(false);
            }
            return;
        }
        log("repos termine apres " + ticksInState + " ticks, chunks charges=" + loaded + " base=" + baseline
                + " distance de vue=" + server.getPlayerList().getViewDistance()
                + " simulation=" + server.getPlayerList().getSimulationDistance());
        start(phases.get(phaseIndex));
    }

    private void start(Phase p) {
        Order.Rect rect = p.rect();
        boolean generation = !mode.equals("reload");
        measure = new Measure(rect, generation, p.measured(), snapshot.getIndex(), disk);
        order = Order.positions(rect, orderSeed);
        requested = 0;
        pending.clear();
        held.clear();
        arrivals.clear();
        groupCpu.clear();
        threadCpu.clear();
        tickMs.clear();
        heapMax = 0;
        sampleThreads(false);
        sampleLoad();
        systemLoad.clear();
        processLoad.clear();
        processCpu0 = os().getProcessCpuTime();
        gcCount0 = gcCount();
        gcTime0 = gcTime();
        t0 = System.nanoTime();
        lastProgress = t0;
        lastSample = t0;
        state = State.RUN;
        ticksInState = 0;
        sampler.begin();
        frames.begin();
        log("debut " + p.name() + " rectangle x0=" + rect.x0() + " z0=" + rect.z0() + " x1=" + rect.x1()
                + " z1=" + rect.z1() + " chunks=" + rect.count());
        drive();
    }

    private void complete(long key, long nanos) {
        if (measure.completed(key, nanos)) {
            lastProgress = Math.max(lastProgress, nanos);
            held.add(key);
        }
    }

    private void drive() {
        ServerChunkCache cache = level.getChunkSource();
        Phase p = phases.get(phaseIndex);
        long now = System.nanoTime();
        for (Arrival arrival = arrivals.poll(); arrival != null; arrival = arrivals.poll()) {
            if (arrival.loaded() && pending.remove(arrival.key())) {
                complete(arrival.key(), arrival.nanos());
            }
        }
        if (now - lastSample >= 1_000_000_000L) {
            lastSample = now;
            sampleThreads(true);
            sampleLoad();
            if (full()) {
                // Filet : un chunk déjà FULL avant sa demande n'émet pas d'évènement.
                for (Long key : new ArrayList<>(pending)) {
                    if (cache.getChunkNow(Order.x(key), Order.z(key)) != null) {
                        pending.remove(key);
                        complete(key, now);
                    }
                }
            }
        }
        List<Long> batch = new ArrayList<>();
        while (requested < order.length && pending.size() < window) {
            long key = order[requested++];
            pending.add(key);
            batch.add(key);
            ChunkPos pos = new ChunkPos(key);
            cache.addRegionTicket(TICKET, pos, ticketDistance(), pos);
        }
        if (!full() && !batch.isEmpty()) {
            request(cache, batch);
        }
        // Comme un joueur qui avance : on lâche ce qui est loin derrière (25 colonnes en bande).
        int keep = Math.max(625, p.rect().width() * 12);
        while (held.size() > keep) {
            release(cache, held.poll());
        }
        boolean stalled = now - lastProgress > 60_000_000_000L;
        boolean tooLong = now - t0 > (order.length > 10_000 ? 600_000_000_000L : 240_000_000_000L);
        if (measure.done() == order.length || stalled || tooLong) {
            finishRun(p, measure.done() == order.length ? "complet" : stalled ? "BLOQUE" : "PLAFOND_DE_TEMPS");
        }
    }

    private void request(ServerChunkCache cache, List<Long> batch) {
        ChunkStatus target = snapshot;
        requester.execute(() -> {
            for (long key : batch) {
                cache.getChunkFuture(Order.x(key), Order.z(key), target, true).whenComplete((result, error) ->
                        arrivals.add(new Arrival(key, System.nanoTime(), error == null && result.left().isPresent())));
            }
        });
    }

    private void release(ServerChunkCache cache, long key) {
        ChunkPos pos = new ChunkPos(key);
        cache.removeRegionTicket(TICKET, pos, ticketDistance(), pos);
    }

    /** Fin du chronomètre : relève les chiffres, lâche tout ; les comptes de sauvegarde continuent. */
    private void finishRun(Phase p, String status) {
        JsonObject samples = sampler.end();
        fps = frames.end();
        sampleThreads(true);
        sampleLoad();
        int done = measure.done();
        long[] doneAt = new long[done];
        for (int i = 0; i < done; i++) {
            doneAt[i] = measure.doneAt(i);
        }
        Arrays.sort(doneAt);
        long end = done > 0 ? doneAt[done - 1] : System.nanoTime();
        double wall = (end - t0) / 1e9;
        double cpu = (os().getProcessCpuTime() - processCpu0) / 1e9;
        double cpuWall = (System.nanoTime() - t0) / 1e9;
        int lo = done / 10;
        int hi = Math.max(lo + 1, done * 9 / 10);
        double steady = done > 20 ? (hi - lo) / ((doneAt[hi] - doneAt[lo]) / 1e9) : 0;
        int[] perSecond = new int[(int) wall + 1];
        for (long nanos : doneAt) {
            perSecond[(int) Math.max(0, Math.min(perSecond.length - 1, (nanos - t0) / 1_000_000_000L))]++;
        }
        double[] ticks = tickMs.stream().mapToDouble(Double::doubleValue).sorted().toArray();

        line = new JsonObject();
        line.addProperty("id", runId);
        line.addProperty("tag", tag);
        line.addProperty("mode", mode);
        line.addProperty("cote", solo ? "solo" : "serveur");
        line.addProperty("passe", p.name());
        line.addProperty("mesuree", p.measured());
        line.addProperty("dimension", dimension.location().toString());
        line.addProperty("instantane", full() ? "FULL" : "CARVERS");
        if (orderSeed == null) {
            line.add("ordre", JsonNull.INSTANCE);
        } else {
            line.addProperty("ordre", orderSeed);
        }
        line.addProperty("fenetre", window);
        JsonObject rectangle = new JsonObject();
        rectangle.addProperty("x0", p.rect().x0());
        rectangle.addProperty("z0", p.rect().z0());
        rectangle.addProperty("x1", p.rect().x1());
        rectangle.addProperty("z1", p.rect().z1());
        line.add("rectangle", rectangle);
        line.addProperty("etat", status);
        line.addProperty("chunks", done);
        line.addProperty("demandes", p.rect().count());
        line.addProperty("chunksNeufs", measure.newChunks());
        line.addProperty("secondes", round(wall));
        line.addProperty("chunksParSeconde", round(wall > 0 ? done / wall : 0));
        line.addProperty("regime10a90", round(steady));
        line.addProperty("ticks", ticks.length);
        line.addProperty("tickMoyenMs", round(Arrays.stream(ticks).average().orElse(0)));
        line.addProperty("tickMedianMs", round(at(ticks, 0.5)));
        line.addProperty("tickP95Ms", round(at(ticks, 0.95)));
        line.addProperty("tickMaxMs", round(at(ticks, 1.0)));
        JsonObject memory = new JsonObject();
        memory.addProperty("xmxMo", Runtime.getRuntime().maxMemory() / 1048576);
        memory.addProperty("tasMaxMo", heapMax / 1048576);
        memory.addProperty("gcNombre", gcCount() - gcCount0);
        memory.addProperty("gcMs", gcTime() - gcTime0);
        line.add("memoire", memory);
        line.addProperty("java", Runtime.version().toString());
        line.addProperty("fils", System.getProperty("max.bg.threads", "defaut"));
        line.addProperty("coeursJvm", round(cpu / cpuWall));
        line.addProperty("chargeSysteme", round(mean(systemLoad)));
        line.addProperty("chargeJvm", round(mean(processLoad)));
        JsonObject groups = new JsonObject();
        groupCpu.forEach((name, nanos) -> {
            double cores = nanos / 1e9 / cpuWall;
            if (cores >= 0.005) {
                groups.addProperty(name, round(cores));
            }
        });
        line.add("coeursParGroupe", groups);
        line.add("releves", samples);
        if (solo) {
            line.add("fps", fps.toJson());
        }
        JsonArray seconds = new JsonArray();
        for (int count : perSecond) {
            seconds.add(count);
        }
        line.add("parSeconde", seconds);

        ServerChunkCache cache = level.getChunkSource();
        pending.forEach(key -> release(cache, key));
        held.forEach(key -> release(cache, key));
        pending.clear();
        held.clear();
        arrivals.clear();
        runState = status;
        state = State.DRAIN;
        ticksInState = 0;
        lastSaveTick = 0;
    }

    /** Attend le déchargement (donc la sauvegarde) de la passe, écrit le monde, puis publie la ligne. */
    private void drain() {
        boolean drained = level.getChunkSource().getLoadedChunksCount() <= baseline + 16
                && ticksInState - lastSaveTick >= QUIET_TICKS;
        if (!drained && ticksInState < DRAIN_LIMIT_TICKS) {
            return;
        }
        log("dechargement " + (drained ? "termine" : "INCOMPLET") + " apres " + ticksInState + " ticks, chunks charges="
                + level.getChunkSource().getLoadedChunksCount() + " base=" + baseline
                + " ticks depuis la derniere sauvegarde de la passe=" + (ticksInState - lastSaveTick));
        server.saveEverything(true, true, true);
        line.addProperty("sauvegardes", measure.saves());
        line.addProperty("chunksReecrits", measure.rewrittenChunks());
        line.addProperty("chunksEcrits", measure.written());
        line.addProperty("chunksAuDela", measure.beyondTarget());
        List<String> reasons = measure.rejections(runState, drained);
        String foreign = Measure.foreignLoad(line.get("chargeSysteme").getAsDouble(),
                line.get("chargeJvm").getAsDouble(), solo);
        if (foreign != null && !tolerateLoad && phases.get(phaseIndex).measured()) {
            reasons.add(foreign);
        }
        if (solo && phases.get(phaseIndex).measured() && fps.images() == 0) {
            reasons.add("aucune image comptée");
        }
        line.addProperty("rejetee", !reasons.isEmpty());
        JsonArray motives = new JsonArray();
        reasons.forEach(motives::add);
        line.add("motifs", motives);
        try {
            Files.writeString(Path.of("bench-results.jsonl"), line + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        log("RESULTAT " + line);
        measure = null;
        phaseIndex++;
        state = State.SETTLE;
        ticksInState = 0;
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

    private void sampleLoad() {
        systemLoad.add(os().getCpuLoad());
        processLoad.add(os().getProcessCpuLoad());
        heapMax = Math.max(heapMax, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
    }

    private void sampleThreads(boolean add) {
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        for (long id : bean.getAllThreadIds()) {
            ThreadInfo info = bean.getThreadInfo(id);
            long cpu = bean.getThreadCpuTime(id);
            if (info == null || cpu < 0) {
                continue;
            }
            Long before = threadCpu.put(id, cpu);
            if (add) {
                String group = info.getThreadName().replaceAll("[-# ]*\\d+$", "");
                groupCpu.merge(group, cpu - (before == null ? 0 : before), Long::sum);
            }
        }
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
