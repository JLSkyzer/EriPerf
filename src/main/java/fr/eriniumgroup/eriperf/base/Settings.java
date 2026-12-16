package fr.eriniumgroup.eriperf.base;

import fr.eriniumgroup.eriperf.config.ConfigFile;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LoadingModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
            "cavetweaks", List.of("optsworldgenvanilla.optimizeAquifer"),
            "lithium", List.of("optsallocs.fastNbtMaps"),
            "canary", List.of("optsallocs.fastNbtMaps"),
            "radium", List.of("optsallocs.fastNbtMaps"));

    private final ThreadCount threads;
    private final Set<String> offSwitches;
    private final Map<ModModule, String> disabled;
    private final Set<ModModule> debug;
    private final boolean counters;
    private final int stallSeconds;
    private final int eventBuffer;
    private final boolean enforceSafeWorldRandomAccess;

    private Settings(ThreadCount threads, Set<String> offSwitches, Map<ModModule, String> disabled,
                     Set<ModModule> debug, boolean counters, int stallSeconds, int eventBuffer,
                     boolean enforceSafeWorldRandomAccess) {
        this.threads = threads;
        this.offSwitches = offSwitches;
        this.disabled = disabled;
        this.debug = debug;
        this.counters = counters;
        this.stallSeconds = stallSeconds;
        this.eventBuffer = eventBuffer;
        this.enforceSafeWorldRandomAccess = enforceSafeWorldRandomAccess;
    }

    public static Settings get() {
        return Holder.LOADED;
    }

    /** Reads every key: the ones that are not read would be removed from the file. */
    public static Settings read(ConfigFile config, ThreadCount.Machine machine) {
        Map<ModModule, String> disabled = new EnumMap<>(ModModule.class);
        Set<ModModule> debug = EnumSet.noneOf(ModModule.class);
        for (ModModule module : ModModule.values()) {
            String key = module.key + ".enabled";
            if (!config.getBoolean(key, true, comment(module))) {
                String mod = config.disabledBy(key);
                disabled.put(module, mod == null ? "config" : "turned off by " + mod);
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

        Set<String> offSwitches = new HashSet<>();
        if (!config.getBoolean("optsworldgenvanilla.optimizeAquifer", true,
                "Faster aquifer computation (underground water and lava)")) {
            offSwitches.add("optsworldgenvanilla.aquifer.");
        }
        if (!config.getBoolean("optsworldgenvanilla.useEndBiomeCache", true,
                "Remember The End's biomes per column; turn off if a datapack makes them depend on the height")) {
            offSwitches.add("optsworldgenvanilla.theendbiomecache.");
        }

        if (!config.getBoolean("optsallocs.fastNbtMaps", true,
                "NBT compounds and lists on fastutil collections; turned off by the Lithium ports, which do the same")) {
            offSwitches.add("optsallocs.nbt.");
        }

        long count = config.getLong("threads.count", 0, 0, 256, "Worker threads; 0 lets threads.formula decide");
        ThreadCount.Formula formula = config.getEnum("threads.formula", ThreadCount.Formula.ERIPERF,
                "eriperf, or c2me for the stricter formula of the original mod");
        boolean counters = config.getBoolean("counters.enabled", true, "Chunk counters and stall watchdog");
        int stall = (int) config.getLong("counters.stallSeconds", 30, 5, 3600,
                "Seconds without any finished step before the last events are logged");
        int buffer = (int) config.getLong("counters.eventBuffer", 256, 16, 65536, "Last events kept in memory");

        boolean enforceRandom = config.getBoolean("fixesworldgenthreadingissues.enforceSafeWorldRandomAccess", true,
                "A server world's random generator used from another thread: crash (true) or only log it (false). "
                        + "Finds mods that draw from it off the server thread; turn off if one does and you cannot remove it");

        return new Settings(ThreadCount.compute(count, formula, machine), offSwitches, disabled, debug,
                counters && !disabled.containsKey(ModModule.BASE), stall, buffer, enforceRandom);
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
        };
    }

    public boolean enforceSafeWorldRandomAccess() {
        return enforceSafeWorldRandomAccess;
    }

    public ThreadCount threads() {
        return threads;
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
            ConfigFile config = ConfigFile.open(FMLPaths.CONFIGDIR.get().resolve("eriperf.toml"),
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
