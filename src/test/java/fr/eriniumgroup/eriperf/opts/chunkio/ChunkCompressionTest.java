package fr.eriniumgroup.eriperf.opts.chunkio;

import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

class ChunkCompressionTest {
    @Test
    void minusOneIsTheGamesOwnCompression() {
        assertSame(RegionFileVersion.VERSION_DEFLATE, ChunkCompression.resolve(-1));
    }

    @Test
    void theThreeCompressionsOfTheGameAreChosenById() {
        assertSame(RegionFileVersion.VERSION_GZIP, ChunkCompression.resolve(1));
        assertSame(RegionFileVersion.VERSION_DEFLATE, ChunkCompression.resolve(2));
        assertSame(RegionFileVersion.VERSION_NONE, ChunkCompression.resolve(3));
    }

    @Test
    void anUnknownIdFallsBackToTheGamesOwn() {
        assertSame(RegionFileVersion.VERSION_DEFLATE, ChunkCompression.resolve(0));
        assertSame(RegionFileVersion.VERSION_DEFLATE, ChunkCompression.resolve(42));
    }
}
