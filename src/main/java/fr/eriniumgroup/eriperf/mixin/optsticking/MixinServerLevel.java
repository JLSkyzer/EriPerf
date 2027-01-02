package fr.eriniumgroup.eriperf.mixin.optsticking;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Shortcuts;
import fr.eriniumgroup.eriperf.base.sections.FactualSection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Random ticks draw positions in every section that has one block able to grow; nearly all fall on a block that does
 * nothing. A bit per position says so without reading the block. The positions drawn are the game's.
 */
@Mixin(ServerLevel.class)
public abstract class MixinServerLevel {
    @WrapOperation(method = "tickChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState eriperf$readOnlyBlocksThatTick(LevelChunkSection section, int x, int y, int z,
                                                      Operation<BlockState> original) {
        if (((FactualSection) section).eriperf$ticksRandomly(x, y, z)) {
            return original.call(section, x, y, z);
        }
        if (Shortcuts.VERIFY) {
            BlockState block = original.call(section, x, y, z);
            Shortcuts.RANDOM_TICKS.same(!FactualSection.TRAITS.ticksRandomly(block), block::toString);
        }
        return Blocks.AIR.defaultBlockState();
    }
}
