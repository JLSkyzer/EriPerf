package fr.eriniumgroup.eriperf.mixin.base;

import fr.eriniumgroup.eriperf.EriPerf;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lecture seule : une ligne au démarrage, qui prouve que les Mixins du jar sont appliqués. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {
    @Inject(method = "runServer", at = @At("HEAD"))
    private void eriperf$announce(CallbackInfo ci) {
        EriPerf.LOGGER.info("EriPerf: mixins applied");
    }
}
