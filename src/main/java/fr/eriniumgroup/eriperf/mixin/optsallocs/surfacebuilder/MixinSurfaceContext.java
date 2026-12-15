/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.surfacebuilder;

import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game builds a memoizing supplier (two objects) at every block of every column. Here the supplier is built
 * once, and {@code updateY} only records the position and forgets the last biome.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$Context")
public class MixinSurfaceContext {
    @Shadow
    @Final
    private Function<BlockPos, Holder<Biome>> biomeGetter;
    @Shadow
    @Final
    private BlockPos.MutableBlockPos pos;
    @Shadow
    private long lastUpdateY;
    @Shadow
    private Supplier<Holder<Biome>> biome;
    @Shadow
    private int blockY;
    @Shadow
    private int waterHeight;
    @Shadow
    private int stoneDepthBelow;
    @Shadow
    private int stoneDepthAbove;

    @Unique
    private int eriperf$x;
    @Unique
    private int eriperf$y;
    @Unique
    private int eriperf$z;
    @Unique
    private Holder<Biome> eriperf$lastBiome;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$lazyBiome(CallbackInfo ci) {
        this.biome = () -> {
            Holder<Biome> known = this.eriperf$lastBiome;
            if (known == null) {
                known = this.biomeGetter.apply(this.pos.set(this.eriperf$x, this.eriperf$y, this.eriperf$z));
                this.eriperf$lastBiome = known;
            }
            return known;
        };
    }

    /**
     * @author ishland
     * @reason no supplier built per block
     */
    @Overwrite
    protected void updateY(int stoneDepthAbove, int stoneDepthBelow, int waterHeight, int blockX, int blockY,
                           int blockZ) {
        ++this.lastUpdateY;
        this.eriperf$x = blockX;
        this.eriperf$y = blockY;
        this.eriperf$z = blockZ;
        this.eriperf$lastBiome = null;
        this.blockY = blockY;
        this.waterHeight = waterHeight;
        this.stoneDepthBelow = stoneDepthBelow;
        this.stoneDepthAbove = stoneDepthAbove;
    }
}
