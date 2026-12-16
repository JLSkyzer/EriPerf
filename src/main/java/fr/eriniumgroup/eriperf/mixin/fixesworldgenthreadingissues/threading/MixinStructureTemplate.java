/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import java.util.Collections;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureTemplate.class)
public class MixinStructureTemplate {
    @Mutable
    @Shadow
    @Final
    private List<StructureTemplate.Palette> palettes;
    @Mutable
    @Shadow
    @Final
    private List<StructureTemplate.StructureEntityInfo> entityInfoList;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$synchronizeLists(CallbackInfo ci) {
        this.palettes = Collections.synchronizedList(this.palettes);
        this.entityInfoList = Collections.synchronizedList(this.entityInfoList);
    }
}
