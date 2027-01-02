package fr.eriniumgroup.eriperf.mixin.base.sections;

import fr.eriniumgroup.eriperf.base.sections.FactualSection;
import fr.eriniumgroup.eriperf.base.sections.SectionFacts;
import java.util.function.Predicate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the {@link SectionFacts} of a section true, at the same places where the game keeps its own block counts. */
@Mixin(LevelChunkSection.class)
public abstract class MixinLevelChunkSection implements FactualSection, SectionFacts.Blocks<BlockState> {
    @Shadow
    @Final
    private PalettedContainer<BlockState> states;

    @Unique
    private final SectionFacts<BlockState> eriperf$facts = new SectionFacts<>(FactualSection.TRAITS);

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"))
    private void eriperf$placed(int x, int y, int z, BlockState block, boolean lock, CallbackInfoReturnable<BlockState> cir) {
        this.eriperf$facts.placed(x, y, z, block);
    }

    /** Also called by a constructor. */
    @Inject(method = {"recalcBlockCounts", "read"}, at = @At("RETURN"))
    private void eriperf$replaced(CallbackInfo ci) {
        if (this.eriperf$facts != null) {
            this.eriperf$facts.forget();
        }
    }

    @Override
    public boolean eriperf$mayHold(Predicate<BlockState> wanted) {
        return this.states.maybeHas(wanted);
    }

    @Override
    public BlockState eriperf$blockAt(int x, int y, int z) {
        return this.states.get(x, y, z);
    }

    @Override
    public boolean eriperf$mayHoldFluid() {
        return this.eriperf$facts.mayHoldFluid(this);
    }

    @Override
    public boolean eriperf$mayHoldOversized() {
        return this.eriperf$facts.mayHoldOversized(this);
    }

    @Override
    public boolean eriperf$ticksRandomly(int x, int y, int z) {
        return this.eriperf$facts.ticksRandomly(x, y, z, this);
    }
}
