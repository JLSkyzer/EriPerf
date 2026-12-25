package fr.eriniumgroup.eriperf.mixin.optschunkio.load;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Heightmap.class)
public abstract class MixinHeightmap {
    /**
     * A chunk read back has all its heightmaps stored, and the game still asks to compute the empty set: it goes down
     * through the air of all 256 columns to fill nothing.
     */
    @Inject(method = "primeHeightmaps", at = @At("HEAD"), cancellable = true)
    private static void eriperf$nothingToCompute(ChunkAccess chunk, Set<Heightmap.Types> types, CallbackInfo ci) {
        if (types.isEmpty()) {
            ci.cancel();
        }
    }
}
