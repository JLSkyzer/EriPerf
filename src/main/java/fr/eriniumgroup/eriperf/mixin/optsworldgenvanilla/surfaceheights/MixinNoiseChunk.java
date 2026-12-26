package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.surfaceheights;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.eriniumgroup.eriperf.optsworldgenvanilla.SurfaceHeights;
import fr.eriniumgroup.eriperf.optsworldgenvanilla.SurfaceHeightsHolder;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseChunk.class)
public abstract class MixinNoiseChunk {
    /** Null where the terrain blends with an older one: the heights then depend on the chunk. */
    @Unique
    private SurfaceHeights eriperf$heights;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void eriperf$shareHeights(int cellCountXZ, RandomState random, int firstX, int firstZ,
                                      NoiseSettings settings, DensityFunctions.BeardifierOrMarker beardifier,
                                      NoiseGeneratorSettings generator, Aquifer.FluidPicker picker, Blender blender,
                                      CallbackInfo ci) {
        if (blender == Blender.empty()) {
            this.eriperf$heights = ((SurfaceHeightsHolder) (Object) random)
                    .eriperf$surfaceHeights(settings.minY(), settings.height(), settings.getCellHeight());
        }
    }

    @WrapMethod(method = "computePreliminarySurfaceLevel")
    private int eriperf$askedByANeighbourBefore(long column, Operation<Integer> original) {
        SurfaceHeights heights = this.eriperf$heights;
        if (heights == null) {
            return original.call(column);
        }
        int height = heights.get(column);
        if (height == SurfaceHeights.MISSING) {
            height = original.call(column);
            heights.put(column, height);
        }
        return height;
    }
}
