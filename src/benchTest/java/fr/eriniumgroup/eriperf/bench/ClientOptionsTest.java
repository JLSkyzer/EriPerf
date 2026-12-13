package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientOptionsTest {
    private static final List<String> FORCED = List.of(
            "pauseOnLostFocus:false", "onboardAccessibility:false", "narrator:0", "fullscreen:false",
            "renderDistance:12", "simulationDistance:10", "enableVsync:false", "maxFps:260",
            "syncChunkWrites:true", "tutorialStep:none", "soundCategory_master:0.0");

    private static List<String> lines(String text) {
        return text.lines().toList();
    }

    @Test
    void newFileGetsTheGameVersionAndEveryForcedSetting() {
        List<String> result = lines(ClientOptions.merge(""));

        // Sans « version », le jeu ferait passer le fichier par toutes ses conversions depuis 0.
        assertEquals("version:3465", result.get(0));
        assertEquals(FORCED, result.subList(1, result.size()));
    }

    @Test
    void forcedSettingsAreReplacedInPlaceAndOthersKept() {
        List<String> result = lines(ClientOptions.merge(
                "version:3465\nfov:0.5\nrenderDistance:32\nlang:fr_fr\npauseOnLostFocus:true\n"));

        assertEquals(List.of("version:3465", "fov:0.5", "renderDistance:12", "lang:fr_fr", "pauseOnLostFocus:false"),
                result.subList(0, 5));
        assertEquals(1 + 1 + 1 + FORCED.size(), result.size());
        for (String line : FORCED) {
            assertEquals(1, result.stream().filter(line::equals).count(), line);
        }
    }

    @Test
    void byteOrderMarkDoesNotHideTheFirstSetting() {
        List<String> result = lines(ClientOptions.merge("﻿narrator:2\r\n"));

        assertTrue(result.contains("narrator:0"));
        assertEquals(1, result.stream().filter(line -> line.contains("narrator:")).count());
    }

    @Test
    void optionsFileIsWrittenInAMissingFolder(@TempDir Path temp) throws IOException {
        Path folder = temp.resolve("client");

        ClientOptions.main(new String[] {folder.toString()});

        assertEquals(ClientOptions.merge(""),
                Files.readString(folder.resolve("options.txt"), StandardCharsets.UTF_8));
    }

    @Test
    void writingTwiceChangesNothing(@TempDir Path temp) throws IOException {
        Files.writeString(temp.resolve("options.txt"), "version:3465\nfov:0.5\n", StandardCharsets.UTF_8);
        ClientOptions.main(new String[] {temp.toString()});
        String first = Files.readString(temp.resolve("options.txt"), StandardCharsets.UTF_8);

        ClientOptions.main(new String[] {temp.toString()});

        assertEquals(first, Files.readString(temp.resolve("options.txt"), StandardCharsets.UTF_8));
    }
}
