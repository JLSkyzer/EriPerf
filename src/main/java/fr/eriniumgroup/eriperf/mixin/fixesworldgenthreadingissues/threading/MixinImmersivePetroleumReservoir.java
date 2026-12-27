package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/**
 * Immersive Petroleum's reservoirs, one chunk at a time. Their generation writes to static collections and a static
 * noise generator with no protection, which was safe as long as the game decorated one chunk at a time; here two
 * threads do, and world creation could fail with a ConcurrentModificationException. Everything else stays parallel.
 */
@Pseudo
@Mixin(targets = "flaxbeard.immersivepetroleum.common.world.FeatureReservoir", remap = false)
public class MixinImmersivePetroleumReservoir {
    @Unique
    private static final Object eriperf$turn = new Object();

    /** {@code Feature.place}; not required, so another version of the mod is left as it is. */
    @WrapMethod(method = "m_142674_", require = 0)
    private boolean eriperf$oneChunkAtATime(FeaturePlaceContext<?> context, Operation<Boolean> original) {
        // The server thread (/place) must not wait here: a worker holding the turn may be waiting for it.
        if (context.level().getLevel().getServer().isSameThread()) {
            return original.call(context);
        }
        synchronized (eriperf$turn) {
            return original.call(context);
        }
    }
}
