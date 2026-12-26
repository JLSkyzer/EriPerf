package fr.eriniumgroup.eriperf.mixin.base.fastworldgen;

import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** For fast generation: the noise settings of one server's registry, before anything is generated from them. */
@Mixin(NoiseGeneratorSettings.class)
public interface NoiseGeneratorSettingsAccessor {
    @Mutable
    @Accessor("noiseSettings")
    void eriperf$setNoiseSettings(NoiseSettings noiseSettings);
}
