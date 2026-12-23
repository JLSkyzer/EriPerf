/*
 * Ported from C2ME (c2me-opts-scheduling, enhanced_autosave.MixinChunk),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.autosave.enhanced;

import fr.eriniumgroup.eriperf.opts.scheduling.ChangedChunks;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkAccess.class)
public abstract class MixinChunkAccess {
    @Inject(method = {"setUnsaved", "setStartForStructure", "setAllStarts", "addReferenceForStructure",
            "setAllReferences"}, at = @At("RETURN"), require = 5)
    private void eriperf$noteTheChange(CallbackInfo ci) {
        ChangedChunks.mark((ChunkAccess) (Object) this);
    }
}
