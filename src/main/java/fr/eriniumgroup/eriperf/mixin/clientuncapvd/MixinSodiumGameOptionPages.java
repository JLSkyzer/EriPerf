/*
 * Ported from C2ME (c2me-client-uncapvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.clientuncapvd;

import fr.eriniumgroup.eriperf.base.Settings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The render distance slider of Embeddium, when it is there, goes as far as the game's. */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.gui.SodiumGameOptionPages", remap = false)
public class MixinSodiumGameOptionPages {
    /** Not required: another version of Embeddium may name its method otherwise, and keeps its own limit then. */
    @ModifyConstant(method = "lambda$general$0", constant = @Constant(intValue = 32), require = 0)
    private static int eriperf$allowFarther(int max) {
        return Settings.get().maxViewDistance();
    }
}
