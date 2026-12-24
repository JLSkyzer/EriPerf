/*
 * Ported from C2ME (c2me-opts-scheduling, fix_unload and general_overheads.MixinThreadedAnvilChunkStorage),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.unload;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Chunks are unloaded in the order they stopped being wanted, and points of interest are still saved a little when the
 * server is late. Unloading everything at once is {@code unload.allatonce}, off by default.
 */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    @Shadow
    @Final
    @Mutable
    LongSet toDrop;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$keepTheOrderOfArrival(CallbackInfo ci) {
        this.toDrop = new LongLinkedOpenHashSet();
    }

    @ModifyArg(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;tick(Ljava/util/function/BooleanSupplier;)V"))
    private BooleanSupplier eriperf$saveSomePointsOfInterestEvenWhenLate(BooleanSupplier haveTime) {
        AtomicInteger asked = new AtomicInteger();
        return () -> asked.getAndIncrement() < 32 || haveTime.getAsBoolean();
    }
}
