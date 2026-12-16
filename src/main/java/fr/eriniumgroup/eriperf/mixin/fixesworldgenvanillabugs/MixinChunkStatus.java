/*
 * Ported from C2ME (c2me-fixes-worldgen-vanilla-bugs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenvanillabugs;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableList;
import fr.eriniumgroup.eriperf.EriPerf;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game asks the chunks around a loaded one for a status that gets lower with the distance. The structure
 * references step needs the structure starts of every chunk up to 8 away, but the table ends one entry short, so the
 * last ring gets {@code empty}. One more {@code structure_starts} entry closes it. This changes the world: every
 * ticket-level range grows by one, and one more ring of chunks is loaded around a generated area.
 */
@Mixin(ChunkStatus.class)
public abstract class MixinChunkStatus {
    @Mutable
    @Shadow
    @Final
    private static List<ChunkStatus> STATUS_BY_RANGE;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void eriperf$appendStructureStarts(CallbackInfo ci) {
        int before = STATUS_BY_RANGE.size();
        List<ChunkStatus> longer = new ArrayList<>(STATUS_BY_RANGE);
        longer.add(ChunkStatus.STRUCTURE_STARTS);
        STATUS_BY_RANGE = ImmutableList.copyOf(longer);
        EriPerf.LOGGER.info("EriPerf: fixes-worldgen-vanilla-bugs: {} chunk status ranges instead of {}",
                STATUS_BY_RANGE.size(), before);
    }
}
