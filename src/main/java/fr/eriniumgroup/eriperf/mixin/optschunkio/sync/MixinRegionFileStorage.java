/*
 * Ported from C2ME (c2me-opts-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkio.sync;

import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drops the game's synchronous writes ({@code sync-chunk-writes}). C2ME does this always; here it applies only with
 * {@code optschunkio.hideSyncDiskWrites = true}.
 */
@Mixin(RegionFileStorage.class)
public class MixinRegionFileStorage {
    @Mutable
    @Shadow
    @Final
    private boolean sync;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$onPostInit(CallbackInfo info) {
        this.sync = false;
    }
}
