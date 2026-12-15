/*
 * Ported from C2ME (c2me-opts-worldgen-vanilla), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt. Rewritten against the game's own code (see docs/ecarts-c2me.md).
 */
package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.theendbiomecache;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Remembers the biome of each (x, z) quart position, per thread: the End's biomes come from a 2D density
 * function, so the height does not change the answer. A datapack that makes the End's erosion depend on the
 * height must turn {@code optsworldgenvanilla.useEndBiomeCache} off.
 */
@Mixin(TheEndBiomeSource.class)
public class MixinTheEndBiomeSource {
    @Unique
    private static final int CAPACITY = 1024;
    @Unique
    private final ThreadLocal<Long2ObjectLinkedOpenHashMap<Holder<Biome>>> eriperf$cache =
            ThreadLocal.withInitial(Long2ObjectLinkedOpenHashMap::new);

    @WrapMethod(method = "getNoiseBiome")
    private Holder<Biome> eriperf$cached(int x, int y, int z, Climate.Sampler sampler,
                                         Operation<Holder<Biome>> original) {
        final Long2ObjectLinkedOpenHashMap<Holder<Biome>> cache = this.eriperf$cache.get();
        final long key = ChunkPos.asLong(x, z);
        Holder<Biome> biome = cache.get(key);
        if (biome == null) {
            biome = original.call(x, y, z, sampler);
            cache.put(key, biome);
            if (cache.size() > CAPACITY) {
                for (int i = 0; i < CAPACITY / 16; i++) {
                    cache.removeFirst();
                }
            }
        }
        return biome;
    }
}
