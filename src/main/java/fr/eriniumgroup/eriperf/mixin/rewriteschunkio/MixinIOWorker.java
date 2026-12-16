/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.rewriteschunkio;

import fr.eriniumgroup.eriperf.rewrites.chunkio.StorageIOWorker;
import net.minecraft.util.thread.ProcessorMailbox;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fail fast: whatever the game's {@link IOWorker} holds is meaningless for {@link StorageIOWorker}. */
@Mixin(IOWorker.class)
public class MixinIOWorker {
    @Mutable
    @Shadow
    @Final
    private Map<ChunkPos, ?> pendingWrites;

    @Mutable
    @Shadow
    @Final
    private RegionFileStorage storage;

    @Mutable
    @Shadow
    @Final
    private AtomicBoolean shutdownRequested;

    @Mutable
    @Shadow
    @Final
    private ProcessorMailbox<?> mailbox;

    @SuppressWarnings("ConstantConditions")
    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$onInit(CallbackInfo ci) {
        if ((Object) this instanceof StorageIOWorker) {
            this.pendingWrites = null;
            this.storage = null;
            this.shutdownRequested = null;
            this.mailbox = null;
        }
    }
}
