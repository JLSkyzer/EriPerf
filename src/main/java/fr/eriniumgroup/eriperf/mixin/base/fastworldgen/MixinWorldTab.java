package fr.eriniumgroup.eriperf.mixin.base.fastworldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.fastworldgen.FastWorldgen;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.worldselection.SwitchGrid;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Consumer;

/** One more switch on the "World" tab, under the game's structures and bonus chest. */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
public abstract class MixinWorldTab {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/screens/worldselection/SwitchGrid$Builder;build(Ljava/util/function/Consumer;)Lnet/minecraft/client/gui/screens/worldselection/SwitchGrid;"))
    private SwitchGrid eriperf$addFastGeneration(SwitchGrid.Builder builder, Consumer<LayoutElement> adder,
                                                 Operation<SwitchGrid> original) {
        builder.addSwitch(Component.translatable("eriperf.fastworldgen"),
                        () -> FastWorldgen.choice(Settings.get().fastNewWorlds()), FastWorldgen::choose)
                .withInfo(Component.translatable("eriperf.fastworldgen.info"));
        return original.call(builder, adder);
    }
}
