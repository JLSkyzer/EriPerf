package fr.eriniumgroup.eriperf.mixin.base.fastworldgen;

import fr.eriniumgroup.eriperf.fastworldgen.FastWorldgen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each new screen starts from the configured choice. In the constructor: a window resize only builds the tabs again. */
@Mixin(CreateWorldScreen.class)
public abstract class MixinCreateWorldScreen {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void eriperf$forgetFastChoice(CallbackInfo ci) {
        FastWorldgen.forgetChoice();
    }
}
