package fr.eriniumgroup.eriperf.client.ambient;

import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/** The biomes of the chunks the client has. Any other kind of chunk is left to the game. */
public record LevelBiomes(Level level) implements AmbientBiomes.Sections<Holder<Biome>> {
    @Override
    @Nullable
    public Holder<Biome> biomeWithoutParticles(int sectionX, int sectionY, int sectionZ) {
        ChunkAccess chunk = level.getChunk(sectionX, sectionZ, ChunkStatus.BIOMES, false);
        if (chunk == null || chunk.getClass() != LevelChunk.class) {
            return null;
        }
        // Above and below the world, the game takes the nearest biome.
        int index = Mth.clamp(sectionY - chunk.getMinSection(), 0, chunk.getSectionsCount() - 1);
        PalettedContainerRO<Holder<Biome>> biomes = chunk.getSection(index).getBiomes();
        return biomes.maybeHas(LevelBiomes::hasParticles) ? null : biomes.get(0, 0, 0);
    }

    public static boolean hasParticles(Holder<Biome> biome) {
        return biome.value().getAmbientParticle().isPresent();
    }
}
