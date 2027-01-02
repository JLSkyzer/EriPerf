package fr.eriniumgroup.eriperf.base;

import com.google.gson.JsonParser;
import fr.eriniumgroup.eriperf.config.ConfigFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsTest {
    @TempDir
    Path dir;

    private Settings read(String toml, Map<String, String> turnedOffBy) throws IOException {
        return read(toml, turnedOffBy, new ThreadCount.Machine(16, 8, false, true));
    }

    private Settings read(String toml, Map<String, String> turnedOffBy, ThreadCount.Machine machine) throws IOException {
        Path file = dir.resolve("eriperf.toml");
        if (toml != null) {
            Files.writeString(file, toml);
        }
        ConfigFile config = ConfigFile.open(file, key -> null, turnedOffBy, message -> {
        });
        return Settings.read(config, machine);
    }

    @Test
    void defaultsTurnEverythingOnExceptDetailedLogs() throws IOException {
        Settings settings = read(null, Map.of());

        for (ModModule module : ModModule.values()) {
            assertEquals(module != ModModule.REWRITES_CHUNK_SERIALIZER, settings.enabled(module), module.id);
            assertFalse(settings.debug(module), module.id);
        }
        assertTrue(settings.counters());
        assertEquals(30, settings.stallSeconds());
        assertEquals(256, settings.eventBuffer());
    }

    @Test
    void eachModuleCanBeTurnedOffAndSaysWhy() throws IOException {
        Settings byFile = read("version = 1\n[serverutils]\nenabled = false\n", Map.of());
        Settings byMod = read("version = 1\n", Map.of("serverutils.enabled", "othermod"));

        assertFalse(byFile.enabled(ModModule.SERVER_UTILS));
        assertEquals("config", byFile.disabledReason(ModModule.SERVER_UTILS));
        assertTrue(byFile.enabled(ModModule.BASE));
        assertEquals("turned off by othermod", byMod.disabledReason(ModModule.SERVER_UTILS));
    }

    @Test
    void theBugFixThatChangesTheWorldCanBeTurnedOffAlone() throws IOException {
        Settings settings = read("version = 1\n[fixesworldgenvanillabugs]\nenabled = false\n", Map.of());

        assertFalse(settings.enabled(ModModule.FIXES_WORLDGEN_VANILLA_BUGS));
        assertTrue(settings.enabled(ModModule.FIXES_WORLDGEN_THREADING_ISSUES));
        assertTrue(settings.enabled(ModModule.FIXES_GENERAL_THREADING_ISSUES));
        assertTrue(settings.enabled(ModModule.FIXES_CHUNKIO_THREADING_ISSUES));
        assertTrue(settings.enabled(ModModule.OPTS_MATH));
    }

    @Test
    void offThreadAccessToTheWorldRandomCrashesUnlessTurnedOff() throws IOException {
        assertTrue(read(null, Map.of()).enforceSafeWorldRandomAccess());
        assertFalse(read("version = 1\n[fixesworldgenthreadingissues]\nenforceSafeWorldRandomAccess = false\n",
                Map.of()).enforceSafeWorldRandomAccess());
    }

    @Test
    void theDiskModulesStartWithC2MEsValuesAndTheGamesOwnSynchronousWrites() throws IOException {
        Settings settings = read(null, Map.of());

        assertTrue(settings.enabled(ModModule.REWRITES_CHUNKIO));
        assertTrue(settings.enabled(ModModule.OPTS_CHUNKIO));
        assertEquals(8192, settings.chunkDataCacheSoftLimit());
        assertEquals(32678, settings.chunkDataCacheLimit());
        assertEquals(-1, settings.chunkStreamVersion());
        assertFalse(settings.hideSyncDiskWrites());
        assertFalse(settings.mixinEnabled("fr.eriniumgroup.eriperf.mixin.optschunkio.compression.MixinRegionFile"));
        assertFalse(settings.mixinEnabled("fr.eriniumgroup.eriperf.mixin.optschunkio.sync.MixinRegionFileStorage"));
        assertTrue(settings.mixinEnabled("fr.eriniumgroup.eriperf.mixin.optschunkio.cache.MixinIOWorker"));
    }

    @Test
    void aCompressionOrAFlagOfTheDiskModuleTurnsItsMixinOn() throws IOException {
        Settings settings = read("version = 1\n[optschunkio]\nchunkStreamVersion = 3\nhideSyncDiskWrites = true\n"
                + "chunkDataCacheSoftLimit = 100\nchunkDataCacheLimit = 200\n", Map.of());

        assertEquals(3, settings.chunkStreamVersion());
        assertTrue(settings.hideSyncDiskWrites());
        assertEquals(100, settings.chunkDataCacheSoftLimit());
        assertEquals(200, settings.chunkDataCacheLimit());
        assertTrue(settings.mixinEnabled("fr.eriniumgroup.eriperf.mixin.optschunkio.compression.MixinRegionFile"));
        assertTrue(settings.mixinEnabled("fr.eriniumgroup.eriperf.mixin.optschunkio.sync.MixinRegionFileStorage"));
    }

    @Test
    void anUnknownCompressionNumberIsIgnored() throws IOException {
        assertEquals(-1, read("version = 1\n[optschunkio]\nchunkStreamVersion = 9\n", Map.of()).chunkStreamVersion());
    }

    @Test
    void theStorageThreadReplacementNeedsTwoWorkerThreadsUnlessAskedFor() throws IOException {
        ThreadCount.Machine small = new ThreadCount.Machine(2, 1, false, true);

        Settings byDefault = read(null, Map.of(), small);
        Settings asked = read("version = 1\n[rewriteschunkio]\nenabled = true\n", Map.of(), small);

        assertEquals(1, byDefault.threads().threads());
        assertFalse(byDefault.enabled(ModModule.REWRITES_CHUNKIO));
        assertEquals("fewer than 2 worker threads", byDefault.disabledReason(ModModule.REWRITES_CHUNKIO));
        assertTrue(byDefault.enabled(ModModule.OPTS_CHUNKIO));
        assertTrue(asked.enabled(ModModule.REWRITES_CHUNKIO));
    }

    @Test
    void parallelGenerationNeedsThreeWorkerThreadsUnlessAskedFor() throws IOException {
        ThreadCount.Machine two = new ThreadCount.Machine(4, 2.8, false, false);

        Settings byDefault = read(null, Map.of(), two);
        assertTrue(byDefault.threads().threads() < 3);
        assertFalse(byDefault.enabled(ModModule.THREADING_WORLDGEN));
        assertEquals("fewer than 3 worker threads", byDefault.disabledReason(ModModule.THREADING_WORLDGEN));
        assertTrue(byDefault.enabled(ModModule.THREADING_LIGHTING));
        Files.delete(dir.resolve("eriperf.toml"));
        assertTrue(read("version = 1\n[threadingworldgen]\nenabled = true\n", Map.of(), two)
                .enabled(ModModule.THREADING_WORLDGEN));
    }

    @Test
    void aModuleIsOffWhenOneItsThreadSafetyReliesOnIsOff() throws IOException {
        Settings general = read("version = 1\n[fixesgeneralthreadingissues]\nenabled = false\n", Map.of());

        for (ModModule module : new ModModule[]{ModModule.THREADING_WORLDGEN, ModModule.THREADING_LIGHTING,
                ModModule.THREADING_CHUNKIO}) {
            assertEquals("needs fixes-general-threading-issues", general.disabledReason(module), module.id);
        }

        Files.delete(dir.resolve("eriperf.toml"));
        Settings worldgen = read("version = 1\n[fixesworldgenthreadingissues]\nenabled = false\n", Map.of());
        assertEquals("needs fixes-worldgen-threading-issues", worldgen.disabledReason(ModModule.THREADING_WORLDGEN));
        assertEquals("needs fixes-worldgen-threading-issues", worldgen.disabledReason(ModModule.THREADING_CHUNKIO));
        assertTrue(worldgen.enabled(ModModule.THREADING_LIGHTING));
    }

    private static final String ENTITIES = "fr.eriniumgroup.eriperf.mixin.optsentities.";

    @Test
    void eachShortcutForEntitiesHasItsOwnSwitch() throws IOException {
        Settings byDefault = read(null, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings noFluids = read("version = 1\n[optsentities]\nfluids = false\n", Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings noSupport = read("version = 1\n[optsentities]\nsupportingBlock = false\n", Map.of());

        assertTrue(byDefault.mixinEnabled(ENTITIES + "fluids.MixinEntity"));
        assertTrue(byDefault.mixinEnabled(ENTITIES + "support.MixinEntity"));
        assertFalse(noFluids.mixinEnabled(ENTITIES + "fluids.MixinEntity"));
        assertTrue(noFluids.mixinEnabled(ENTITIES + "support.MixinEntity"));
        assertTrue(noSupport.mixinEnabled(ENTITIES + "fluids.MixinEntity"));
        assertFalse(noSupport.mixinEnabled(ENTITIES + "support.MixinEntity"));
    }

    @Test
    void ambientParticlesHaveTheirOwnSwitch() throws IOException {
        String rendering = "fr.eriniumgroup.eriperf.mixin.clientrendering.";
        Settings byDefault = read(null, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings noAmbient = read("version = 1\n[clientrendering]\nambientParticles = false\n", Map.of());

        assertTrue(byDefault.mixinEnabled(rendering + "ambient.MixinClientLevel"));
        assertFalse(noAmbient.mixinEnabled(rendering + "ambient.MixinClientLevel"));
        assertTrue(noAmbient.mixinEnabled(rendering + "MixinHumanoidArmorLayer"));
    }

    @Test
    void theShortcutsAreComparedWithTheGameOnlyOnRequest() throws IOException {
        Settings byDefault = read(null, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings asked = read("version = 1\n[debug]\nverifyShortcuts = true\n", Map.of());

        assertFalse(byDefault.verifyShortcuts());
        assertTrue(asked.verifyShortcuts());
    }

    private static final String SCHEDULING = "fr.eriniumgroup.eriperf.mixin.optsscheduling.";
    private static final String ASYNC_REQUEST =
            "fr.eriniumgroup.eriperf.mixin.optschunkaccess.asyncrequest.MixinServerChunkCache";

    @Test
    void schedulingStartsWithC2MEsValues() throws IOException {
        Settings settings = read(null, Map.of());

        assertEquals(Settings.AutoSaveMode.ENHANCED, settings.autoSaveMode());
        assertEquals(20_000, settings.autoSaveDelayMillis());
        assertEquals(100_000, settings.midTickChunkTasksInterval());
        assertEquals(5_000_000, settings.midTickChunkTasksBudget());
        // Not C2ME's: measured in flight, the ticks are longer with these tasks than without.
        assertFalse(settings.mixinEnabled(SCHEDULING + "midtick.MixinLevel"));
        assertTrue(settings.mixinEnabled(SCHEDULING + "autosave.disable.MixinChunkMap"));
        assertTrue(settings.mixinEnabled(SCHEDULING + "autosave.enhanced.MixinChunkMap"));
        assertTrue(settings.mixinEnabled(ASYNC_REQUEST));
    }

    @Test
    void theSurroundingsOfAPlayerLoadAsFastAsPossibleUnlessAPaceIsSet() throws IOException {
        Settings byDefault = read(null, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings paced = read("version = 1\n[loading]\nchunksPerSecond = 150\n", Map.of());

        assertEquals(0, byDefault.chunksPerSecond());
        assertEquals(150, paced.chunksPerSecond());
    }

    @Test
    void theAutoSaveDelayIsNotShorterThanTheGamesOwnWaitBetweenTwoSaves() throws IOException {
        Settings settings = read("version = 1\n[optsscheduling]\nautoSaveDelayMillis = 0\n", Map.of());

        assertTrue(settings.autoSaveDelayMillis() >= 10_000);
    }

    @Test
    void theAutoSaveModeChoosesItsMixins() throws IOException {
        Settings vanilla = read("version = 1\n[optsscheduling]\nautoSaveMode = \"VANILLA\"\n", Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings periodic = read("version = 1\n[optsscheduling]\nautoSaveMode = \"PERIODIC\"\n", Map.of());

        assertFalse(vanilla.mixinEnabled(SCHEDULING + "autosave.disable.MixinChunkMap"));
        assertFalse(vanilla.mixinEnabled(SCHEDULING + "autosave.enhanced.MixinChunkMap"));
        assertTrue(periodic.mixinEnabled(SCHEDULING + "autosave.disable.MixinChunkMap"));
        assertFalse(periodic.mixinEnabled(SCHEDULING + "autosave.enhanced.MixinChunkMap"));
        assertTrue(periodic.mixinEnabled(SCHEDULING + "unload.MixinChunkMap"));
    }

    @Test
    void midTickChunkTasksCanBeTurnedOnAndAModCanStillTurnThemOff() throws IOException {
        String on = "version = 1\n[optsscheduling]\nmidTickChunkTasks = true\n";
        Settings byFile = read(on, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings byMod = read(on, Map.of("optsscheduling.midTickChunkTasks", "dimthread"));

        assertTrue(byFile.mixinEnabled(SCHEDULING + "midtick.MixinLevel"));
        assertFalse(byMod.mixinEnabled(SCHEDULING + "midtick.MixinLevel"));
    }

    @Test
    void theAsyncChunkRequestCanBeTurnedOff() throws IOException {
        Settings settings = read("version = 1\n[optschunkaccess]\nasyncChunkRequest = false\n", Map.of());

        assertFalse(settings.mixinEnabled(ASYNC_REQUEST));
        assertTrue(settings.mixinEnabled(SCHEDULING + "autosave.enhanced.MixinChunkMap"));
    }

    @Test
    void unloadingIsSpreadOverTicksAsTheGameDoesUnlessAskedOtherwise() throws IOException {
        Settings byDefault = read(null, Map.of());
        Files.delete(dir.resolve("eriperf.toml"));
        Settings asC2me = read("version = 1\n[optsscheduling]\nunloadAllAtOnce = true\n", Map.of());

        assertFalse(byDefault.mixinEnabled(SCHEDULING + "unload.allatonce.MixinChunkMap"));
        assertTrue(byDefault.mixinEnabled(SCHEDULING + "unload.MixinChunkMap"));
        assertTrue(asC2me.mixinEnabled(SCHEDULING + "unload.allatonce.MixinChunkMap"));
    }

    @Test
    void chunksBeyondTheSimulationDistanceAreLoadedAFewAtATime() throws IOException {
        Settings settings = read(null, Map.of());

        assertEquals(settings.threads().threads() + 1, settings.noTickMaxConcurrentChunkLoads());
        assertTrue(settings.noTickCompatibilityMode());
        assertFalse(settings.noTickEnsureChunkCorrectness());
    }

    @Test
    void theHighestViewDistanceOfTheOptionsFollowsTheMemory() throws IOException {
        assertEquals(16, maxViewDistanceWith(0.9));
        assertEquals(32, maxViewDistanceWith(2));
        assertEquals(54, maxViewDistanceWith(8));
        assertEquals(248, maxViewDistanceWith(1000));
    }

    @Test
    void theHighestViewDistanceCanBeSet() throws IOException {
        Settings settings = read("version = 1\n[clientuncapvd]\nmaxViewDistance = 64\n", Map.of());

        assertEquals(64, settings.maxViewDistance());
    }

    private int maxViewDistanceWith(double memGb) throws IOException {
        Files.deleteIfExists(dir.resolve("eriperf.toml"));
        return read(null, Map.of(), new ThreadCount.Machine(16, memGb, true, true)).maxViewDistance();
    }

    @Test
    void theExperimentalChunkSerializerRunsOnlyWhenAskedForAndOnTheRewrittenStorage() throws IOException {
        Settings asked = read("version = 1\n[rewriteschunkserializer]\nenabled = true\n", Map.of());
        assertTrue(asked.enabled(ModModule.REWRITES_CHUNK_SERIALIZER));

        Settings without = read("version = 1\n[rewriteschunkserializer]\nenabled = true\n"
                + "[rewriteschunkio]\nenabled = false\n", Map.of());
        assertFalse(without.enabled(ModModule.REWRITES_CHUNK_SERIALIZER));
        assertTrue(without.disabledReason(ModModule.REWRITES_CHUNK_SERIALIZER).contains("rewrites-chunkio"));
    }

    @Test
    void turningBaseOffTurnsEveryModuleOff() throws IOException {
        Settings settings = read("version = 1\n[base]\nenabled = false\n", Map.of());

        assertFalse(settings.enabled(ModModule.BASE));
        assertFalse(settings.enabled(ModModule.SERVER_UTILS));
        assertEquals("base is off", settings.disabledReason(ModModule.SERVER_UTILS));
        assertFalse(settings.counters());
    }

    @Test
    void everyDeclaredMixinBelongsToAModule() throws IOException {
        try (var stream = SettingsTest.class.getResourceAsStream("/eriperf.mixins.json")) {
            assertNotNull(stream);
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            String root = json.get("package").getAsString();
            var mixins = json.getAsJsonArray("mixins");

            assertFalse(mixins.isEmpty());
            mixins.forEach(mixin -> assertNotNull(ModModule.ofMixin(root + "." + mixin.getAsString())));
        }
        assertThrows(IllegalStateException.class,
                () -> ModModule.ofMixin("fr.eriniumgroup.eriperf.mixin.nowhere.Mixin"));
    }

    @Test
    void namedStepsAreGeneratedOneAtATimeAndTheRestInParallel() throws IOException {
        Settings defaults = read("version = 1\n", Map.of());
        Settings named = read("version = 1\n[threadingworldgen]\noneAtATime = \"Surface, noise\"\n", Map.of());
        Settings features = read("version = 1\n[threadingworldgen]\nallowThreadedFeatures = false\n", Map.of());
        Settings unknown = read("version = 1\n[threadingworldgen]\noneAtATime = \"surface, light\"\n", Map.of());

        assertEquals(EnumSet.noneOf(Settings.WorldgenStep.class), defaults.oneAtATime());
        assertEquals(EnumSet.of(Settings.WorldgenStep.SURFACE, Settings.WorldgenStep.NOISE), named.oneAtATime());
        assertEquals(EnumSet.of(Settings.WorldgenStep.FEATURES), features.oneAtATime());
        assertEquals(EnumSet.noneOf(Settings.WorldgenStep.class), unknown.oneAtATime(), "an unknown name: the default");
    }
}
