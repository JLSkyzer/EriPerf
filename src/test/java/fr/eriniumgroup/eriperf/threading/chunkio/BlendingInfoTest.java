package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlendingInfoTest {
    private static final int RADIUS = 7;

    /** One empty set per region the square around {@code pos} touches, in the order the finder is asked for them. */
    private static List<BitSet> empty(ChunkPos pos, List<int[]> regions) {
        List<BitSet> sets = new ArrayList<>();
        BlendingInfo.forEachRegion(pos, RADIUS, (x, z) -> {
            regions.add(new int[]{x, z});
            sets.add(new BitSet());
        });
        return sets;
    }

    private static void markOld(List<BitSet> sets, List<int[]> regions, int chunkX, int chunkZ) {
        for (int i = 0; i < regions.size(); i++) {
            if (regions.get(i)[0] == (chunkX >> 5) && regions.get(i)[1] == (chunkZ >> 5)) {
                sets.get(i).set((chunkZ & 31) * 32 + (chunkX & 31));
                return;
            }
        }
        throw new AssertionError("chunk outside the asked regions");
    }

    @Test
    void asksEveryRegionTheSquareTouches() {
        List<int[]> regions = new ArrayList<>();
        empty(new ChunkPos(16, 16), regions);
        assertEquals(1, regions.size());
        regions.clear();
        empty(new ChunkPos(0, 0), regions);
        assertEquals(4, regions.size());
    }

    @Test
    void noOldChunkNoBlending() {
        ChunkPos pos = new ChunkPos(2, -3);
        assertFalse(BlendingInfo.needsBlending(pos, RADIUS, empty(pos, new ArrayList<>())));
    }

    @Test
    void anOldChunkInTheSquareAsksForBlendingAndOneJustOutsideDoesNot() {
        ChunkPos pos = new ChunkPos(0, 0);
        for (int[] offset : new int[][]{{-RADIUS, -RADIUS}, {RADIUS, RADIUS}, {0, 0}, {-RADIUS, RADIUS}}) {
            List<int[]> regions = new ArrayList<>();
            List<BitSet> sets = empty(pos, regions);
            markOld(sets, regions, offset[0], offset[1]);
            assertTrue(BlendingInfo.needsBlending(pos, RADIUS, sets), offset[0] + "," + offset[1]);
        }
        for (int[] offset : new int[][]{{-RADIUS - 1, 0}, {0, RADIUS + 1}}) {
            List<int[]> regions = new ArrayList<>();
            List<BitSet> sets = empty(pos, regions);
            markOld(sets, regions, offset[0], offset[1]);
            assertFalse(BlendingInfo.needsBlending(pos, RADIUS, sets), offset[0] + "," + offset[1]);
        }
    }
}
