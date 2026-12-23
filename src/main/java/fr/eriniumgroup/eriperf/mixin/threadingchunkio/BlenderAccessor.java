package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Blender.class)
public interface BlenderAccessor {
    @Accessor("HEIGHT_BLENDING_RANGE_CHUNKS")
    static int eriperf$blendingRange() {
        throw new AssertionError();
    }
}
