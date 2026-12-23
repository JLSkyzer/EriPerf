/*
 * Ported from C2ME (c2me-client-uncapvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.clientuncapvd;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Settings;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Options.class)
public abstract class MixinOptions {
    @Shadow
    @Final
    private OptionInstance<Integer> renderDistance;

    /**
     * Before the saved options are read, so that a render distance above 32 is kept from one start to the next (C2ME
     * changes the slider after reading them).
     */
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;load()V"))
    private void eriperf$allowFarther(Options options, Operation<Void> original) {
        OptionInstance.IntRange range = new OptionInstance.IntRange(2, Settings.get().maxViewDistance());
        // By reflection: the type of the field that holds the range is not visible from here.
        set("f_231476_", range);
        set("f_231477_", range.codec());
        original.call(options);
    }

    @Unique
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void set(String srgName, Object value) {
        ObfuscationReflectionHelper.setPrivateValue((Class) OptionInstance.class, this.renderDistance, value, srgName);
    }
}
