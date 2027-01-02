package fr.eriniumgroup.eriperf.client.ambient;

import java.util.Arrays;
import javax.annotation.Nullable;

/**
 * Which chunk sections around the player have no biome with ambient particles (the ash and spores of the Nether), read
 * once per pass of the game over the blocks around the player.
 */
public final class AmbientBiomes<B> {
    /** The game draws blocks up to 31 away and looks at biomes 2 further: 3 sections on each side. */
    private static final int REACH = 3;
    private static final int SIDE = 2 * REACH + 1;
    private static final Object MAY_HAVE_PARTICLES = new Object();

    public interface Sections<B> {
        /** A biome of this section if none of its biomes has ambient particles, else null. */
        @Nullable
        B biomeWithoutParticles(int sectionX, int sectionY, int sectionZ);
    }

    private final Sections<B> sections;
    private final Object[] known = new Object[SIDE * SIDE * SIDE];
    private boolean started;
    private int firstX;
    private int firstY;
    private int firstZ;

    public AmbientBiomes(Sections<B> sections) {
        this.sections = sections;
    }

    public void startAround(int blockX, int blockY, int blockZ) {
        Arrays.fill(known, null);
        firstX = (blockX >> 4) - REACH;
        firstY = (blockY >> 4) - REACH;
        firstZ = (blockZ >> 4) - REACH;
        started = true;
    }

    public void stop() {
        started = false;
    }

    /** A biome near this block if the block's own has no ambient particles for certain; null to ask the game. */
    @Nullable
    public B withoutParticles(int blockX, int blockY, int blockZ) {
        if (!started) {
            return null;
        }
        // The game picks one of the cells of 4 blocks around (block - 2): all of them must be free of particles.
        int minX = blockX - 2 >> 4;
        int minY = blockY - 2 >> 4;
        int minZ = blockZ - 2 >> 4;
        int maxX = (blockX - 2 >> 2) + 1 >> 2;
        int maxY = (blockY - 2 >> 2) + 1 >> 2;
        int maxZ = (blockZ - 2 >> 2) + 1 >> 2;
        B biome = null;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    biome = ofSection(x, y, z);
                    if (biome == null) {
                        return null;
                    }
                }
            }
        }
        return biome;
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private B ofSection(int sectionX, int sectionY, int sectionZ) {
        int x = sectionX - firstX;
        int y = sectionY - firstY;
        int z = sectionZ - firstZ;
        if (x < 0 || x >= SIDE || y < 0 || y >= SIDE || z < 0 || z >= SIDE) {
            return null;
        }
        int index = (y * SIDE + z) * SIDE + x;
        Object biome = known[index];
        if (biome == null) {
            biome = sections.biomeWithoutParticles(sectionX, sectionY, sectionZ);
            if (biome == null) {
                biome = MAY_HAVE_PARTICLES;
            }
            known[index] = biome;
        }
        return biome == MAY_HAVE_PARTICLES ? null : (B) biome;
    }
}
