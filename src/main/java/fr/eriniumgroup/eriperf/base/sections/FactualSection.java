package fr.eriniumgroup.eriperf.base.sections;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A {@code LevelChunkSection} that remembers its {@link SectionFacts}. */
public interface FactualSection {
    SectionFacts.Traits<BlockState> TRAITS = new SectionFacts.Traits<>() {
        @Override
        public boolean holdsFluid(BlockState block) {
            return !block.getFluidState().isEmpty();
        }

        @Override
        public boolean isOversized(BlockState block) {
            // The two kinds of blocks the game looks for around the box it tests (BlockCollisions).
            return block.hasLargeCollisionShape() || block.is(Blocks.MOVING_PISTON);
        }

        @Override
        public boolean ticksRandomly(BlockState block) {
            return block.isRandomlyTicking() || block.getFluidState().isRandomlyTicking();
        }
    };

    boolean eriperf$mayHoldFluid();

    boolean eriperf$mayHoldOversized();

    boolean eriperf$ticksRandomly(int x, int y, int z);
}
