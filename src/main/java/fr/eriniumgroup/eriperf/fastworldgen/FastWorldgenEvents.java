package fr.eriniumgroup.eriperf.fastworldgen;

import fr.eriniumgroup.eriperf.EriPerf;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.mixin.base.fastworldgen.NoiseGeneratorSettingsAccessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.io.IOException;
import java.io.UncheckedIOException;

public final class FastWorldgenEvents {
    private FastWorldgenEvents() {
    }

    /**
     * Before the levels are created, so before anything is generated. The noise settings are changed in the server's
     * registry, which is loaded again for every world: nothing of it is written into {@code level.dat}. Last, so that a
     * mod that replaces the generator there is done.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeLevels(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        boolean newWorld = !server.getWorldData().overworldData().isInitialized();
        boolean asked = FastWorldgen.takeChoice(Settings.get().fastNewWorlds());
        LevelStem overworld = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).get(LevelStem.OVERWORLD);
        ChunkGenerator generator = overworld == null ? null : overworld.generator();
        NoiseGeneratorSettings settings = generator instanceof NoiseBasedChunkGenerator noise
                ? noise.generatorSettings().value() : null;
        boolean applies = settings != null && FastWorldgen.widens(settings.noiseSettings().noiseSizeHorizontal());
        int version;
        try {
            version = FastWorldgen.version(server.getWorldPath(LevelResource.ROOT), newWorld, asked && applies);
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
        if (newWorld && asked && !applies) {
            EriPerf.LOGGER.warn("EriPerf: fast generation asked for, but the terrain of this world is not made on noise "
                    + "cells of 4 blocks (flat world, or a generator of its own): generated normally");
        }
        if (version == 0) {
            return;
        }
        if (!applies) {
            EriPerf.LOGGER.warn("EriPerf: this world was created with fast generation, but its terrain is no longer "
                    + "made on noise cells of 4 blocks: left as it is");
            return;
        }
        NoiseSettings noise = settings.noiseSettings();
        ((NoiseGeneratorSettingsAccessor) (Object) settings).eriperf$setNoiseSettings(
                new NoiseSettings(noise.minY(), noise.height(), FastWorldgen.CELL_SIZE, noise.noiseSizeVertical()));
        EriPerf.LOGGER.info("EriPerf: fast generation (version {}): Overworld noise cells of 8 blocks instead of 4",
                version);
    }
}
