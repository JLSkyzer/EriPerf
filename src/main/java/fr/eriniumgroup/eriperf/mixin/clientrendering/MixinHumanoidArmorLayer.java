package fr.eriniumgroup.eriperf.mixin.clientrendering;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.client.rendering.ArmorTextureName;
import java.util.Locale;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge names the texture of each piece of armour on each frame with {@code String.format}, slow for a plain join. */
@Mixin(HumanoidArmorLayer.class)
public abstract class MixinHumanoidArmorLayer {
    @WrapOperation(method = "getArmorResource", remap = false, at = @At(value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/util/Locale;Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;"))
    private String eriperf$joinTheName(Locale locale, String pattern, Object[] values, Operation<String> original) {
        String name = ArmorTextureName.format(pattern, values);
        return name != null ? name : original.call(locale, pattern, values);
    }
}
