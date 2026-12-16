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
        Path file = dir.resolve("eriperf.toml");
        if (toml != null) {
            Files.writeString(file, toml);
        }
        ConfigFile config = ConfigFile.open(file, key -> null, turnedOffBy, message -> {
        });
        return Settings.read(config, new ThreadCount.Machine(16, 8, false, true));
    }

    @Test
    void defaultsTurnEverythingOnExceptDetailedLogs() throws IOException {
        Settings settings = read(null, Map.of());

        for (ModModule module : ModModule.values()) {
            assertTrue(settings.enabled(module), module.id);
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
}
