package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.threading.chunkio.MainThreadActions;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.CapabilityProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk built off the server thread has its capabilities attached on it: mods' code runs there. */
@Mixin(LevelChunk.class)
public class MixinLevelChunk {
    @WrapOperation(method = "<init>*", at = @At(value = "INVOKE", remap = false, target = "Lnet/minecraftforge/common/capabilities/CapabilityProvider$AsField;initInternal()V"))
    private void eriperf$attachOnServerThread(CapabilityProvider.AsField<LevelChunk> provider, Operation<Void> original) {
        MainThreadActions.runOrDefer(() -> original.call(provider));
    }
}
