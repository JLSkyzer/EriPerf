package fr.eriniumgroup.eriperf.fastworldgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastWorldgenTest {
    @TempDir
    Path world;

    private Path file() {
        return world.resolve(FastWorldgen.FILE);
    }

    @Test
    void aNewWorldAskedForIsFastAndStaysSo() throws IOException {
        assertEquals(FastWorldgen.VERSION, FastWorldgen.version(world, true, true));

        // Reopened: neither the button nor the setting can change it any more.
        assertEquals(FastWorldgen.VERSION, FastWorldgen.version(world, false, false));
    }

    @Test
    void aNewWorldNotAskedForIsNormalAndLeavesNoFile() throws IOException {
        assertEquals(0, FastWorldgen.version(world, true, false));

        assertFalse(Files.exists(file()));
    }

    @Test
    void anExistingNormalWorldNeverBecomesFast() throws IOException {
        assertEquals(0, FastWorldgen.version(world, false, true));

        assertFalse(Files.exists(file()));
    }

    @Test
    void aVersionThisModDoesNotKnowStopsTheWorldAndKeepsTheFile() throws IOException {
        Files.writeString(file(), "version=2\n");

        IOException error = assertThrows(IOException.class, () -> FastWorldgen.version(world, false, false));

        assertTrue(error.getMessage().contains(FastWorldgen.FILE), error.getMessage());
        assertEquals("version=2\n", Files.readString(file()));
    }

    @Test
    void anUnreadableFileStopsTheWorld() throws IOException {
        Files.writeString(file(), "");

        assertThrows(IOException.class, () -> FastWorldgen.version(world, true, false));
    }

    @Test
    void theChoiceForTheNextWorldIsUsedOnce() {
        FastWorldgen.forgetChoice();
        assertFalse(FastWorldgen.choice(false));
        assertTrue(FastWorldgen.choice(true));

        FastWorldgen.choose(true);
        assertTrue(FastWorldgen.choice(false));
        assertTrue(FastWorldgen.takeChoice(false));

        assertFalse(FastWorldgen.takeChoice(false));
    }

    @Test
    void onlyCellsOfFourBlocksAreWidened() {
        assertTrue(FastWorldgen.widens(1));
        // The End's cells, and settings already widened: left as they are.
        assertFalse(FastWorldgen.widens(2));
        assertFalse(FastWorldgen.widens(4));
    }
}
