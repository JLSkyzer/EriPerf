package fr.eriniumgroup.eriperf.mixin.optsworldgenvanilla.surfaceheights;

import fr.eriniumgroup.eriperf.optsworldgenvanilla.SurfaceHeights;
import fr.eriniumgroup.eriperf.optsworldgenvanilla.SurfaceHeightsHolder;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(RandomState.class)
public abstract class MixinRandomState implements SurfaceHeightsHolder {
    @Unique
    private volatile SurfaceHeights eriperf$heights;

    @Override
    public SurfaceHeights eriperf$surfaceHeights(int minY, int height, int cellHeight) {
        SurfaceHeights heights = this.eriperf$heights;
        if (heights == null) {
            synchronized (this) {
                heights = this.eriperf$heights;
                if (heights == null) {
                    heights = this.eriperf$heights = new SurfaceHeights(minY, height, cellHeight);
                }
            }
        }
        return heights.matches(minY, height, cellHeight) ? heights : null;
    }
}
