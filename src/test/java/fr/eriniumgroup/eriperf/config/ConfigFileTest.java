package fr.eriniumgroup.eriperf.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigFileTest {
    @TempDir
    Path dir;

    private final List<String> warnings = new ArrayList<>();

    private Path file() {
        return dir.resolve("eriperf.toml");
    }

    private ConfigFile open(Map<String, String> overrides, Map<String, String> incompatible) {
        return ConfigFile.open(file(), overrides::get, incompatible, warnings::add);
    }

    private ConfigFile open() {
        return open(Map.of(), Map.of());
    }

    private void write(String text) throws IOException {
        Files.writeString(file(), text);
    }

    @Test
    void freshFileWritesDefaultPlaceholdersWithTheDefaultInTheComment() throws IOException {
        ConfigFile config = open();

        assertTrue(config.getBoolean("serverutils.enabled", true, "Server commands"));
        assertEquals(30, config.getLong("counters.stallSeconds", 30, 5, 3600, "Stall delay"));
        config.save();

        String text = Files.readString(file());
        assertTrue(text.contains("enabled = \"default\""), text);
        assertTrue(text.contains("(Default: true) Server commands"), text);
        assertTrue(text.contains("(Default: 30) Stall delay"), text);
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void userValueWinsEvenWrittenAsText() throws IOException {
        write("version = 1\n[a]\nflag = \"false\"\nnumber = 12\n");
        ConfigFile config = open();

        assertFalse(config.getBoolean("a.flag", true, "flag"));
        assertEquals(12, config.getLong("a.number", 3, 1, 100, "number"));
        config.save();

        assertTrue(Files.readString(file()).contains("number = 12"));
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void oneValueStoredLaterLeavesTheRestOfTheFileAsItWas() throws IOException {
        write("version = 1\n# kept\n[a]\nflag = false\n[loading]\nchunksPerSecond = \"default\"\n");

        ConfigFile.store(file(), "loading.chunksPerSecond", 60, warnings::add);

        String text = Files.readString(file());
        assertTrue(text.contains("chunksPerSecond = 60"), text);
        assertTrue(text.contains("flag = false"), text);
        assertTrue(text.contains("# kept"), text);
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    void invalidValueFallsBackToTheDefaultAndSaysSo() throws IOException {
        write("version = 1\n[a]\nflag = \"maybe\"\nnumber = 0\nchoice = \"nope\"\n");
        ConfigFile config = open();

        assertTrue(config.getBoolean("a.flag", true, "flag"));
        assertEquals(3, config.getLong("a.number", 3, 1, 100, "number"));
        assertEquals(Colour.RED, config.getEnum("a.choice", Colour.RED, "choice"));
        config.save();

        assertEquals(3, warnings.size(), warnings.toString());
        assertTrue(warnings.get(1).contains("a.number") && warnings.get(1).contains("0"), warnings.get(1));
        assertTrue(Files.readString(file()).contains("number = \"default\""));
    }

    @Test
    void enumIgnoresCase() throws IOException {
        write("version = 1\n[a]\nchoice = \"blue\"\n");

        assertEquals(Colour.BLUE, open().getEnum("a.choice", Colour.RED, "choice"));
    }

    @Test
    void systemPropertyOverridesTheFileWithoutBeingWritten() throws IOException {
        write("version = 1\n[a]\nflag = true\n");
        ConfigFile config = open(Map.of("a.flag", "false"), Map.of());

        assertFalse(config.getBoolean("a.flag", true, "flag"));
        config.save();

        assertTrue(Files.readString(file()).contains("flag = true"));
    }

    @Test
    void unreadableFileIsKeptAsideAndReplaced() throws IOException {
        write("this is [not toml");
        ConfigFile config = open();

        assertTrue(config.getBoolean("a.flag", true, "flag"));
        config.save();

        assertEquals("this is [not toml", Files.readString(dir.resolve("eriperf.toml.bak")));
        assertTrue(Files.readString(file()).contains("version = 1"));
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void anotherVersionIsKeptAsideAndReplaced() throws IOException {
        write("version = 7\n[a]\nflag = false\n");
        ConfigFile config = open();

        assertTrue(config.getBoolean("a.flag", true, "flag"));

        assertTrue(Files.readString(dir.resolve("eriperf.toml.bak")).contains("version = 7"));
    }

    @Test
    void unusedKeysAreRemoved() throws IOException {
        write("version = 1\n[a]\nflag = false\nold = 3\n[gone]\nkey = 1\n");
        ConfigFile config = open();

        config.getBoolean("a.flag", true, "flag");
        config.save();

        String text = Files.readString(file());
        assertFalse(text.contains("old"), text);
        assertFalse(text.contains("gone"), text);
        assertTrue(text.contains("flag = false"), text);
    }

    @Test
    void anotherModCanTurnASwitchOffAndTheFileSaysWhy() throws IOException {
        ConfigFile config = open(Map.of(), Map.of("a.flag", "othermod"));

        assertFalse(config.getBoolean("a.flag", true, "flag"));
        assertEquals("othermod", config.disabledBy("a.flag"));
        config.save();

        assertTrue(Files.readString(file()).contains("Turned off by othermod"), Files.readString(file()));
    }

    @Test
    void aValueWhereASectionIsExpectedIsReportedAndReplaced() throws IOException {
        write("version = 1\nthreads = 4\ncounters = false\n");
        ConfigFile config = open();

        assertEquals(0, config.getLong("threads.count", 0, 0, 64, "count"));
        assertTrue(config.getBoolean("counters.enabled", true, "counters"));
        config.save();

        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("threads") && warnings.get(0).contains("4"), warnings.get(0));
        assertTrue(Files.readString(file()).contains("[threads]"), Files.readString(file()));
    }

    @Test
    void aSectionWhereAValueIsExpectedFallsBackToTheDefault() throws IOException {
        write("version = 1\n[a.flag]\nx = 1\n");
        ConfigFile config = open();

        assertTrue(config.getBoolean("a.flag", true, "flag"));
        config.save();

        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void aFileThatCannotBeWrittenDoesNotStopTheGame() throws IOException {
        write("version = 1\n[a]\nflag = false\n");
        ConfigFile config = open();
        assertFalse(config.getBoolean("a.flag", true, "flag"));
        assertTrue(file().toFile().setReadOnly());

        try {
            config.save();
        } finally {
            file().toFile().setWritable(true);
        }

        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void anUnreadableFileThatCannotBeMovedIsLeftAloneAndDefaultsApply() throws IOException {
        write("this is [not toml");
        Files.createDirectories(dir.resolve("eriperf.toml.bak").resolve("in the way"));

        ConfigFile config = open();
        assertTrue(config.getBoolean("a.flag", true, "flag"));
        config.save();

        assertEquals("this is [not toml", Files.readString(file()));
    }

    private enum Colour {
        RED, BLUE
    }
}
