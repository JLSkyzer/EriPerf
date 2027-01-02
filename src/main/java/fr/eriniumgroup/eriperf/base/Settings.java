package fr.eriniumgroup.eriperf.base;

import fr.eriniumgroup.eriperf.config.ConfigFile;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The configuration, read once when the first mixin decision is needed, before the game classes load. */
public final class Settings {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf config");
    /** A mod lists here, in its {@code [modproperties]}, the EriPerf switches that must be off when it is present. */
    private static final String INCOMPATIBLE_PROPERTY = "eriperf:incompatibleConfig";

    /** Installed mods that ask for one of our switches to be off, as C2ME does ({@code incompatibleMod}). */
    private static final Map<String, List<String>> KNOWN_INCOMPATIBLE = Map.of(
            "architectury", List.of("rewriteschunkserializer.enabled"),
            "bobby", List.of("clientuncapvd.enabled"),
            "cavetweaks", List.of("optsworldgenvanilla.optimizeAquifer"),
            "lithium", List.of("optsallocs.fastNbtMaps"),
            "canary", List.of("optsallocs.fastNbtMaps"),
            "radium", List.of("optsallocs.fastNbtMaps"),
            "radon", List.of("threadingchunkio.enabled"),
            "dimthread", List.of("optsscheduling.midTickChunkTasks"),
            // Its ships are blocks the sections around an entity know nothing about.
            "valkyrienskies", List.of("optsentities.fluids", "optsentities.supportingBlock"));

    /** The generation steps that parallel generation runs side by side. */
    public enum WorldgenStep {
        STRUCTURE_STARTS, STRUCTURE_REFERENCES, BIOMES, NOISE, SURFACE, CARVERS, FEATURES
    }

    /** How changed chunks are saved between two full saves. */
    public enum AutoSaveMode {
        /** The game's: a few chunks on every tick. */
        VANILLA,
        /** Only while the server has time to spare, and only chunks left alone for a while. */
        ENHANCED,
        /** Only the full save the game does every few minutes. */
        PERIODIC
    }

    private final ThreadCount threads;
    private final Set<String> offSwitches;
    private final Map<ModModule, String> disabled;
    private final Set<ModModule> debug;
    private final boolean counters;
    private final int stallSeconds;
    private final int eventBuffer;
    private final boolean enforceSafeWorldRandomAccess;
    private final long chunkDataCacheSoftLimit;
    private final long chunkDataCacheLimit;
    private final int chunkStreamVersion;
    private final boolean hideSyncDiskWrites;
    private final Set<WorldgenStep> oneAtATime;
    private final boolean reduceLockRadius;
    private final boolean asyncScheduling;
    private final long midTickChunkTasksInterval;
    private final long midTickChunkTasksBudget;
    private final AutoSaveMode autoSaveMode;
    private final long autoSaveDelayMillis;
    private final int noTickMaxConcurrentChunkLoads;
    private final int chunksPerSecond;
    private final boolean noTickCompatibilityMode;
    private final boolean noTickEnsureChunkCorrectness;
    private final int maxViewDistance;
    private final boolean verifyChunkSerializer;
    private final boolean fastNewWorlds;
    private final boolean verifyShortcuts;

    private Settings(ThreadCount threads, Set<String> offSwitches, Map<ModModule, String> disabled,
                     Set<ModModule> debug, boolean counters, int stallSeconds, int eventBuffer,
                     boolean enforceSafeWorldRandomAccess, long chunkDataCacheSoftLimit, long chunkDataCacheLimit,
                     int chunkStreamVersion, boolean hideSyncDiskWrites, Set<WorldgenStep> oneAtATime, boolean reduceLockRadius,
                     boolean asyncScheduling, long midTickChunkTasksInterval, long midTickChunkTasksBudget,
                     AutoSaveMode autoSaveMode,
                     long autoSaveDelayMillis, int noTickMaxConcurrentChunkLoads, boolean noTickCompatibilityMode,
                     boolean noTickEnsureChunkCorrectness, int maxViewDistance,
                     boolean verifyChunkSerializer, int chunksPerSecond, boolean fastNewWorlds,
                     boolean verifyShortcuts) {
        this.threads = threads;
        this.offSwitches = offSwitches;
        this.disabled = disabled;
        this.debug = debug;
        this.counters = counters;
        this.stallSeconds = stallSeconds;
        this.eventBuffer = eventBuffer;
        this.enforceSafeWorldRandomAccess = enforceSafeWorldRandomAccess;
        this.chunkDataCacheSoftLimit = chunkDataCacheSoftLimit;
        this.chunkDataCacheLimit = chunkDataCacheLimit;
        this.chunkStreamVersion = chunkStreamVersion;
        this.hideSyncDiskWrites = hideSyncDiskWrites;
        this.oneAtATime = oneAtATime;
        this.reduceLockRadius = reduceLockRadius;
        this.asyncScheduling = asyncScheduling;
        this.midTickChunkTasksInterval = midTickChunkTasksInterval;
        this.midTickChunkTasksBudget = midTickChunkTasksBudget;
        this.autoSaveMode = autoSaveMode;
        this.autoSaveDelayMillis = autoSaveDelayMillis;
        this.noTickMaxConcurrentChunkLoads = noTickMaxConcurrentChunkLoads;
        this.noTickCompatibilityMode = noTickCompatibilityMode;
        this.noTickEnsureChunkCorrectness = noTickEnsureChunkCorrectness;
        this.maxViewDistance = maxViewDistance;
        this.verifyChunkSerializer = verifyChunkSerializer;
        this.chunksPerSecond = chunksPerSecond;
        this.fastNewWorlds = fastNewWorlds;
        this.verifyShortcuts = verifyShortcuts;
    }

    public static Settings get() {
        return Holder.LOADED;
    }

    /** Applies a pace chosen in game, and keeps it for the next start. */
    public static void chooseChunksPerSecond(int chunksPerSecond) {
        LoadingPace.players().set(chunksPerSecond);
        ConfigFile.store(configPath(), "loading.chunksPerSecond", chunksPerSecond, LOGGER::warn);
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("eriperf.toml");
    }

    /** Reads every key: the ones that are not read would be removed from the file. */
    public static Settings read(ConfigFile config, ThreadCount.Machine machine) {
        long count = config.getLong("threads.count", 0, 0, 256, "Worker threads; 0 lets threads.formula decide");
        ThreadCount.Formula formula = config.getEnum("threads.formula", ThreadCount.Formula.ERIPERF,
                "eriperf, or c2me for the stricter formula of the original mod");
        ThreadCount threads = ThreadCount.compute(count, formula, machine);

        Map<ModModule, String> disabled = new EnumMap<>(ModModule.class);
        Set<ModModule> debug = EnumSet.noneOf(ModModule.class);
        for (ModModule module : ModModule.values()) {
            String key = module.key + ".enabled";
            boolean fewThreads = threads.threads() < minimumThreads(module);
            // C2ME calls its serializer experimental and leaves it off.
            boolean experimental = module == ModModule.REWRITES_CHUNK_SERIALIZER;
            if (!config.getBoolean(key, !fewThreads && !experimental, comment(module))) {
                String mod = config.disabledBy(key);
                disabled.put(module, mod != null ? "turned off by " + mod
                        : fewThreads ? "fewer than " + minimumThreads(module) + " worker threads" : "config");
            }
            if (config.getBoolean("log." + module.key, false, "Detailed log of " + module.id)) {
                debug.add(module);
            }
        }
        if (disabled.containsKey(ModModule.BASE)) {
            for (ModModule module : ModModule.values()) {
                disabled.putIfAbsent(module, "base is off");
            }
        }

        // These run game code on the worker threads: without the fixes it is not safe there.
        requires(disabled, ModModule.THREADING_CHUNKIO,
                ModModule.FIXES_GENERAL_THREADING_ISSUES, ModModule.FIXES_WORLDGEN_THREADING_ISSUES);
        requires(disabled, ModModule.THREADING_WORLDGEN,
                ModModule.FIXES_GENERAL_THREADING_ISSUES, ModModule.FIXES_WORLDGEN_THREADING_ISSUES);
        requires(disabled, ModModule.THREADING_LIGHTING, ModModule.FIXES_GENERAL_THREADING_ISSUES);

        // It hands bytes to the storage thread, which the game's own writer cannot take.
        requires(disabled, ModModule.REWRITES_CHUNK_SERIALIZER, ModModule.REWRITES_CHUNKIO);

        Set<String> offSwitches = new HashSet<>();
        if (!config.getBoolean("optsworldgenvanilla.optimizeAquifer", true,
                "Faster aquifer computation (underground water and lava)")) {
            offSwitches.add("optsworldgenvanilla.aquifer.");
        }
        if (!config.getBoolean("optsworldgenvanilla.useEndBiomeCache", true,
                "Remember The End's biomes per column; turn off if a datapack makes them depend on the height")) {
            offSwitches.add("optsworldgenvanilla.theendbiomecache.");
        }
        if (!config.getBoolean("optsworldgenvanilla.shareSurfaceHeights", true,
                "Compute the ground height of a column once for all the chunks around it that ask for it; turn off "
                        + "if a mod's density functions depend on the chunk being generated")) {
            offSwitches.add("optsworldgenvanilla.surfaceheights.");
        }

        if (!config.getBoolean("optsallocs.fastNbtMaps", true,
                "NBT compounds and lists on fastutil collections; turned off by the Lithium ports, which do the same")) {
            offSwitches.add("optsallocs.nbt.");
        }

        boolean counters = config.getBoolean("counters.enabled", true, "Chunk counters and stall watchdog");
        int stall = (int) config.getLong("counters.stallSeconds", 30, 5, 3600,
                "Seconds without any finished step before the last events are logged");
        int buffer = (int) config.getLong("counters.eventBuffer", 256, 16, 65536, "Last events kept in memory");

        boolean enforceRandom = config.getBoolean("fixesworldgenthreadingissues.enforceSafeWorldRandomAccess", true,
                "A server world's random generator used from another thread: crash (true) or only log it (false). "
                        + "Finds mods that draw from it off the server thread; turn off if one does and you cannot remove it");

        long softLimit = config.getLong("optschunkio.chunkDataCacheSoftLimit", 8192, 1, Long.MAX_VALUE,
                "Soft limit for the game's own chunk writer's cache of data waiting to be written (used when "
                        + "rewriteschunkio is off)");
        long hardLimit = config.getLong("optschunkio.chunkDataCacheLimit", 32678, 1, Long.MAX_VALUE,
                "Hard limit for that cache: past it, writes to disk are forced");
        int streamVersion = (int) config.getLong("optschunkio.chunkStreamVersion", -1, -1, 3,
                "Compression of newly saved chunks: -1 the game's (zlib), 1 gzip, 2 zlib, 3 none (fastest, more disk). "
                        + "Chunks already saved stay readable");
        if (streamVersion == -1) {
            offSwitches.add("optschunkio.compression.");
        }
        boolean hideSync = config.getBoolean("optschunkio.hideSyncDiskWrites", false,
                "Ignore sync-chunk-writes of server.properties, as C2ME does. Faster, but a power cut or system crash "
                        + "can then corrupt the region files; leave off unless the disk is slow");
        if (!hideSync) {
            offSwitches.add("optschunkio.sync.");
        }
        if (!config.getBoolean("optschunkio.keepUnchangedChunks", false,
                "Do not save again a finished chunk that was read back and did not change: less work and fewer "
                        + "disk writes. Off until tried with your mods: one that changes a chunk without marking it "
                        + "relies on that write")) {
            offSwitches.add("optschunkio.unchanged.");
        }

        boolean threadedFeatures = config.getBoolean("threadingworldgen.allowThreadedFeatures", true,
                "Generate decorations (trees, ores...) in parallel; turn off if a mod's decorations misbehave");
        Set<WorldgenStep> oneAtATime = config.getEnumSet("threadingworldgen.oneAtATime", WorldgenStep.class,
                "Steps run one chunk at a time, the others staying parallel, for a mod that is not safe in one of them: "
                        + "structure_starts, structure_references, biomes, noise, surface, carvers, features "
                        + "(comma separated)");
        if (!threadedFeatures) {
            oneAtATime.add(WorldgenStep.FEATURES);
        }
        boolean reduceLocks = config.getBoolean("threadingworldgen.reduceLockRadius", true,
                "Let steps run closer to each other; turn off if a mod writes far from the chunk it generates");
        boolean asyncScheduling = config.getBoolean("threadingworldgen.asyncScheduling", true,
                "Prepare the steps off the server thread");

        if (!config.getBoolean("optsscheduling.unloadAllAtOnce", false,
                "Unload on the same tick everything no longer wanted, as C2ME does, instead of spreading it over the "
                        + "ticks that have time: chunks leave memory sooner, the slowest ticks get longer")) {
            offSwitches.add("optsscheduling.unload.allatonce.");
        }

        if (!config.getBoolean("optsscheduling.midTickChunkTasks", false,
                "Run a waiting chunk task now and then while the server ticks entities, blocks and chunks, as C2ME does: "
                        + "meant to bring chunks sooner on a busy server, at the price of longer ticks. Off because no "
                        + "measure showed that gain, and the slowest ticks were longer with it")) {
            offSwitches.add("optsscheduling.midtick.");
        }
        long midTickInterval = config.getLong("optsscheduling.midTickChunkTasksInterval", 100_000, 1, Long.MAX_VALUE,
                "Nanoseconds at least between two of those tasks");
        long midTickBudget = config.getLong("optsscheduling.midTickChunkTasksBudget", 5_000_000, 0, Long.MAX_VALUE,
                "Nanoseconds one tick may spend on those tasks: none starts beyond them, the one started is finished");
        AutoSaveMode autoSave = config.getEnum("optsscheduling.autoSaveMode", AutoSaveMode.ENHANCED,
                "ENHANCED saves changed chunks while the server has time to spare, VANILLA as the game does on every "
                        + "tick, PERIODIC only with the full save every few minutes");
        long autoSaveDelay = config.getLong("optsscheduling.autoSaveDelayMillis", 20_000, 10_000, Long.MAX_VALUE,
                "ENHANCED only: milliseconds a chunk is left alone before it is saved; one that keeps changing is saved "
                        + "after three times as long");
        if (autoSave == AutoSaveMode.VANILLA) {
            offSwitches.add("optsscheduling.autosave.");
        } else if (autoSave == AutoSaveMode.PERIODIC) {
            offSwitches.add("optsscheduling.autosave.enhanced.");
        }
        if (!config.getBoolean("optschunkaccess.asyncChunkRequest", true,
                "A chunk asked for from another thread no longer makes the server thread wait for it; turn off if a "
                        + "mod misbehaves")) {
            offSwitches.add("optschunkaccess.asyncrequest.");
        }

        if (!config.getBoolean("optsentities.fluids", true,
                "Do not read the blocks around an entity to find the fluids that push it when its chunk sections hold none")) {
            offSwitches.add("optsentities.fluids.");
        }
        if (!config.getBoolean("optsentities.supportingBlock", true,
                "Read only the blocks an entity touches to find the one it stands on, not those around them")) {
            offSwitches.add("optsentities.support.");
        }
        if (!config.getBoolean("clientrendering.ambientParticles", true,
                "Client: look for the biome of the blocks around the player only near biomes that have ambient particles")) {
            offSwitches.add("clientrendering.ambient.");
        }
        boolean verifyShortcuts = config.getBoolean("debug.verifyShortcuts", false,
                "Run the shortcuts of opts-entities, opts-ticking and client-rendering and the game's own way, compare and "
                        + "log the differences; slower");

        int noTickLoads = (int) config.getLong("notickvd.maxConcurrentChunkLoads", threads.threads() + 1, 1,
                Integer.MAX_VALUE, "Chunks beyond the simulation distance loaded at once: lower for the nearest ones "
                        + "to arrive sooner, higher to load them all faster");
        boolean noTickCompatibility = config.getBoolean("notickvd.compatibilityMode", true,
                "Send those chunks in a task of their own, safer with other mods");
        boolean noTickCorrectness = config.getBoolean("notickvd.ensureChunkCorrectness", false,
                "Send a chunk a second time when it starts ticking; more network traffic");
        int maxViewDistance = (int) config.getLong("clientuncapvd.maxViewDistance", defaultMaxViewDistance(machine.memGb()),
                2, 248, "Highest render distance offered in the video settings; the default follows the memory");

        int chunksPerSecond = (int) config.getLong("loading.chunksPerSecond", 0, 0, 100_000,
                "Chunks a second loaded around the players: 0 as fast as the machine can; a lower pace keeps more "
                        + "frames per second while terrain loads. The world is the same at any pace");

        boolean fastNewWorlds = config.getBoolean("fastworldgen.newWorlds", false,
                "Worlds created from now on get fast generation: about 10 % faster, a slightly different terrain. Also "
                        + "the starting position of the button of the world creation screen. An existing world never changes");

        boolean verifySerializer = config.getBoolean("rewriteschunkserializer.verify", false,
                "Also serialize each saved chunk as the game does, compare and log the differences; slower");

        return new Settings(threads, offSwitches, disabled, debug,
                counters && !disabled.containsKey(ModModule.BASE), stall, buffer, enforceRandom, softLimit, hardLimit,
                streamVersion, hideSync, oneAtATime, reduceLocks, asyncScheduling, midTickInterval, midTickBudget, autoSave,
                autoSaveDelay, noTickLoads, noTickCompatibility, noTickCorrectness, maxViewDistance, verifySerializer,
                chunksPerSecond, fastNewWorlds, verifyShortcuts);
    }

    /** C2ME's: the largest distance whose chunks, at 0.6 MiB each, still leave 1 GiB of the memory. */
    static int defaultMaxViewDistance(double memGb) {
        if (memGb < 1) {
            return 16;
        }
        if (memGb < 3) {
            return 32;
        }
        for (int distance = 33; distance <= 248; distance++) {
            if (Math.pow(distance * 2 + 1, 2) * 0.6 / 1024 > memGb - 1) {
                return distance - 1;
            }
        }
        return 248;
    }

    /** C2ME's defaults (ioSystem.replaceImpl, threadedWorldGen.enabled). */
    private static int minimumThreads(ModModule module) {
        return switch (module) {
            case REWRITES_CHUNKIO -> 2;
            case THREADING_WORLDGEN -> 3;
            default -> 0;
        };
    }

    private static void requires(Map<ModModule, String> disabled, ModModule module, ModModule... needed) {
        for (ModModule other : needed) {
            if (disabled.containsKey(other)) {
                disabled.putIfAbsent(module, "needs " + other.id);
            }
        }
    }

    private static String comment(ModModule module) {
        return switch (module) {
            case BASE -> "Shared parts; off turns every module off";
            case SERVER_UTILS -> "The /eriperf command";
            case OPTS_MATH -> "Faster noise sampling, same results";
            case OPTS_WORLDGEN_GENERAL -> "Cheaper random generators for structures and positions, same results";
            case OPTS_WORLDGEN_VANILLA -> "Faster aquifers, fluid levels and End biomes";
            case OPTS_ALLOCS -> "Fewer objects created while generating and saving";
            case FIXES_CHUNKIO_THREADING_ISSUES -> "Thread safety fixes for chunk reading and saving";
            case FIXES_GENERAL_THREADING_ISSUES -> "Thread safety fixes for chunk holders and tickets, and detectors of off-thread calls";
            case FIXES_WORLDGEN_THREADING_ISSUES -> "Thread safety fixes for structures and world random access during generation";
            case FIXES_WORLDGEN_VANILLA_BUGS -> "Fixes a vanilla bug: structure references need one more ring of chunks at structure_starts. "
                    + "This changes which chunks get loaded, so the world is not identical to the game's";
            case REWRITES_CHUNKIO -> "Replaces the game's chunk reader and writer by one thread of its own, with the same files. "
                    + "On by default only with at least 2 worker threads";
            case OPTS_CHUNKIO -> "Chunk compression choice, optional unsynchronized writes, cap on the writer's cache, "
                    + "cheaper reading of saved chunks";
            case THREADING_CHUNKIO -> "Reads chunks into game objects and writes them back on the mod's worker threads; "
                    + "Forge events and capabilities stay on the server thread";
            case THREADING_WORLDGEN -> "Generates several chunks at once on the mod's worker threads";
            case THREADING_LIGHTING -> "Gives the light of each level a thread of its own";
            case OPTS_SCHEDULING -> "When chunk work is done: unloading, saving, tasks between two ticks and during them";
            case OPTS_CHUNK_ACCESS -> "Chunks asked for from other threads";
            case NOTICKVD -> "Chunks between the simulation distance and the view distance are loaded without ticking; "
                    + "the view distance can go beyond 32";
            case CLIENT_UNCAPVD -> "Client: render distance beyond 32 in the video settings";
            case REWRITES_CHUNK_SERIALIZER -> "EXPERIMENTAL, keep backups: saves chunks without building their tags; "
                    + "stands aside when a mod listens to the chunk save event or changes the serializer";
            case OPTS_ENTITIES -> "Entities read fewer blocks around them on each tick, same behaviour";
            case OPTS_TICKING -> "Random ticks (crops, grass, leaves...) no longer read the blocks that do nothing, same behaviour";
            case CLIENT_RENDERING -> "Client: less work for each entity drawn, same picture";
        };
    }

    public boolean enforceSafeWorldRandomAccess() {
        return enforceSafeWorldRandomAccess;
    }

    public long chunkDataCacheSoftLimit() {
        return chunkDataCacheSoftLimit;
    }

    public long chunkDataCacheLimit() {
        return chunkDataCacheLimit;
    }

    /** -1 for the game's own, else the id of a {@code RegionFileVersion}. */
    public int chunkStreamVersion() {
        return chunkStreamVersion;
    }

    public boolean hideSyncDiskWrites() {
        return hideSyncDiskWrites;
    }

    /** The steps parallel generation still runs one chunk at a time. */
    public Set<WorldgenStep> oneAtATime() {
        return oneAtATime;
    }

    public boolean reduceLockRadius() {
        return reduceLockRadius;
    }

    public boolean asyncScheduling() {
        return asyncScheduling;
    }

    public long midTickChunkTasksInterval() {
        return midTickChunkTasksInterval;
    }

    public long midTickChunkTasksBudget() {
        return midTickChunkTasksBudget;
    }

    public AutoSaveMode autoSaveMode() {
        return autoSaveMode;
    }

    public long autoSaveDelayMillis() {
        return autoSaveDelayMillis;
    }

    public ThreadCount threads() {
        return threads;
    }

    public int chunksPerSecond() {
        return chunksPerSecond;
    }

    public int noTickMaxConcurrentChunkLoads() {
        return noTickMaxConcurrentChunkLoads;
    }

    public boolean noTickCompatibilityMode() {
        return noTickCompatibilityMode;
    }

    public boolean noTickEnsureChunkCorrectness() {
        return noTickEnsureChunkCorrectness;
    }

    public int maxViewDistance() {
        return maxViewDistance;
    }

    /** Whether a world created now gets fast generation, unless its creation screen says otherwise. */
    public boolean fastNewWorlds() {
        return fastNewWorlds;
    }

    public boolean verifyShortcuts() {
        return verifyShortcuts;
    }

    public boolean verifyChunkSerializer() {
        return verifyChunkSerializer;
    }

    /** False for a mixin whose own switch is off ({@code mixin.<module>.<group>.Name}). */
    public boolean mixinEnabled(String mixinClassName) {
        String name = mixinClassName.toLowerCase(Locale.ROOT);
        for (String off : offSwitches) {
            if (name.contains(".mixin." + off)) {
                return false;
            }
        }
        return true;
    }

    public boolean enabled(ModModule module) {
        return !disabled.containsKey(module);
    }

    public String disabledReason(ModModule module) {
        return disabled.get(module);
    }

    public boolean debug(ModModule module) {
        return debug.contains(module);
    }

    public boolean counters() {
        return counters;
    }

    public int stallSeconds() {
        return stallSeconds;
    }

    public int eventBuffer() {
        return eventBuffer;
    }

    private static final class Holder {
        static final Settings LOADED = load();

        private static Settings load() {
            ConfigFile config = ConfigFile.open(configPath(),
                    key -> System.getProperty("eriperf.config." + key), turnedOffByMods(), LOGGER::warn);
            Settings settings = read(config, new ThreadCount.Machine(Runtime.getRuntime().availableProcessors(),
                    Runtime.getRuntime().maxMemory() / 1024.0 / 1024.0 / 1024.0, FMLEnvironment.dist.isClient(),
                    System.getProperty("os.name").startsWith("Windows")));
            config.save();
            return settings;
        }

        private static Map<String, String> turnedOffByMods() {
            Map<String, String> turnedOff = new HashMap<>();
            LoadingModList.get().getMods().forEach(mod -> {
                if (mod.getModProperties().get(INCOMPATIBLE_PROPERTY) instanceof List<?> keys) {
                    keys.forEach(key -> turnedOff.put(String.valueOf(key), mod.getModId()));
                }
                KNOWN_INCOMPATIBLE.getOrDefault(mod.getModId(), List.of()).forEach(key -> turnedOff.put(key, mod.getModId()));
            });
            return turnedOff;
        }
    }
}
