/*
 * Ported from C2ME (c2me-opts-chunk-access, async_chunk_request),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optschunkaccess.asyncrequest;

import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import fr.eriniumgroup.eriperf.opts.chunkaccess.RequestedChunks;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.TicketType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A stopping server drops every ticket but a few on each turn, among them the one the game files for a chunk asked from
 * another thread ({@code unknown}), which it keeps. Ours is kept too, or the request fails: C2ME drops it.
 */
@Mixin(DistanceManager.class)
public abstract class MixinDistanceManager {
    @ModifyExpressionValue(method = "removeTicketsOnClosing", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/ImmutableSet;of(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Lcom/google/common/collect/ImmutableSet;",
            remap = false))
    private ImmutableSet<TicketType<?>> eriperf$keepRequests(ImmutableSet<TicketType<?>> kept) {
        return ImmutableSet.<TicketType<?>>builder().addAll(kept).add(RequestedChunks.TICKET).build();
    }
}
