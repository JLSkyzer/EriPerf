/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import fr.eriniumgroup.eriperf.threading.chunkio.BlendingAware;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.concurrent.CompletableFuture;

@Mixin(ProtoChunk.class)
public class MixinProtoChunk implements BlendingAware {
    @Unique
    private volatile CompletableFuture<Boolean> eriperf$needBlending;

    @Override
    public CompletableFuture<Boolean> eriperf$needBlending() {
        return this.eriperf$needBlending;
    }

    @Override
    public void eriperf$setNeedBlending(CompletableFuture<Boolean> needBlending) {
        this.eriperf$needBlending = needBlending;
    }
}
