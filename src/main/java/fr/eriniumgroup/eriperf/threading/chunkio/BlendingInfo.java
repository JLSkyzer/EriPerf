/*
 * Ported from C2ME (c2me-threading-chunkio, BlendingInfoUtil and MixinProtoChunk), Copyright (c) 2021-2024 ishland and
 * contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.threading.chunkio;

import net.minecraft.world.level.ChunkPos;

import java.util.BitSet;
import java.util.List;

/** Whether chunks of an older version lie around a chunk, from the game's per-region sets of such chunks. */
public final class BlendingInfo {
    private BlendingInfo() {
    }

    public interface RegionConsumer {
        void accept(int regionX, int regionZ);
    }

    /** The regions the square of {@code radius} chunks around {@code pos} touches, x first. */
    public static void forEachRegion(ChunkPos pos, int radius, RegionConsumer consumer) {
        for (int x = (pos.x - radius) >> 5; x <= (pos.x + radius) >> 5; x++) {
            for (int z = (pos.z - radius) >> 5; z <= (pos.z + radius) >> 5; z++) {
                consumer.accept(x, z);
            }
        }
    }

    /** {@code regions} holds one set per region, in the order of {@link #forEachRegion}. */
    public static boolean needsBlending(ChunkPos pos, int radius, List<BitSet> regions) {
        int[] index = {0};
        boolean[] found = {false};
        forEachRegion(pos, radius, (regionX, regionZ) -> {
            BitSet old = regions.get(index[0]++);
            if (found[0] || old.isEmpty()) {
                return;
            }
            int baseX = regionX << 5;
            int baseZ = regionZ << 5;
            for (int x = Math.max(pos.x - radius - baseX, 0); x <= Math.min(pos.x + radius - baseX, 31); x++) {
                for (int z = Math.max(pos.z - radius - baseZ, 0); z <= Math.min(pos.z + radius - baseZ, 31); z++) {
                    if (old.get(z * 32 + x)) {
                        found[0] = true;
                        return;
                    }
                }
            }
        });
        return found[0];
    }
}
