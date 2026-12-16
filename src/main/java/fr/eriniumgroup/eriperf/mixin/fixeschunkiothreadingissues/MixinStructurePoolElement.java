/*
 * Ported from C2ME (c2me-fixes-chunkio-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixeschunkiothreadingissues;

import com.mojang.serialization.Codec;
import fr.eriniumgroup.eriperf.fixes.chunkio.SynchronizedCodec;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructurePoolElement.class)
public class MixinStructurePoolElement {
    @Mutable
    @Shadow
    @Final
    public static Codec<StructurePoolElement> CODEC;

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void eriperf$synchronizeCodec(CallbackInfo ci) {
        CODEC = new SynchronizedCodec<>(CODEC);
    }
}
