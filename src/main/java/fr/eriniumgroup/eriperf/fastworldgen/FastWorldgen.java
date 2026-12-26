package fr.eriniumgroup.eriperf.fastworldgen;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Fast generation: the terrain's shape is computed on cells twice as wide, for a slightly different world. Chosen when a
 * world is created, then read from a file in its folder, so that no later setting can change a world's terrain.
 */
public final class FastWorldgen {
    public static final String FILE = "eriperf-worldgen.properties";
    /** Of the way the terrain is changed: a world keeps the one it was created with. */
    public static final int VERSION = 1;
    /** {@code size_horizontal} of the noise settings in a fast world: cells of 8 blocks instead of 4. */
    public static final int CELL_SIZE = 2;
    private static final String KEY = "version";

    /** What the button of the world creation screen says, until a world takes it. */
    private static Boolean chosen;

    private FastWorldgen() {
    }

    /**
     * @param newWorld true while the world has not been generated yet
     * @param asked    whether fast generation was chosen, for a new world
     * @return the version of the fast generation of this world, 0 for a normal one
     * @throws IOException the file of the world cannot be read, or says a version this mod does not know: generating
     *                     with anything else would not join the terrain already there
     */
    public static int version(Path worldFolder, boolean newWorld, boolean asked) throws IOException {
        Path file = worldFolder.resolve(FILE);
        if (Files.exists(file)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            String version = String.valueOf(properties.getProperty(KEY)).trim();
            if (!version.equals(String.valueOf(VERSION))) {
                throw new IOException("Unknown fast generation version \"" + version + "\" in " + file
                        + ": update EriPerf, this world cannot be generated with this one");
            }
            return VERSION;
        }
        if (!newWorld || !asked) {
            return 0;
        }
        Files.writeString(file, "# EriPerf: this world was created with fast generation. Do not edit or delete:\n"
                + "# new terrain would no longer join the terrain already there.\n"
                + KEY + "=" + VERSION + "\n", StandardCharsets.UTF_8);
        return VERSION;
    }

    public static synchronized void choose(boolean fast) {
        chosen = fast;
    }

    public static synchronized void forgetChoice() {
        chosen = null;
    }

    /** What the button shows. */
    public static synchronized boolean choice(boolean configured) {
        return chosen != null ? chosen : configured;
    }

    /** For the world about to start; the choice is not kept for the next one. */
    public static synchronized boolean takeChoice(boolean configured) {
        boolean choice = choice(configured);
        chosen = null;
        return choice;
    }

    /** Only the cells of 4 blocks are widened: wider ones are already coarse, and were not measured. */
    public static boolean widens(int noiseSizeHorizontal) {
        return noiseSizeHorizontal == 1;
    }
}
