/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ResourceLocation.class)
public class MixinResourceLocation {
    @Shadow
    @Final
    protected String namespace;
    @Shadow
    @Final
    protected String path;

    /** The text is rebuilt at most once per thread that asks first: a {@code String} is safe to share. */
    @Unique
    private String eriperf$text;

    /**
     * @author ishland
     * @reason the text is asked for again and again (registry lookups, logging, codecs)
     */
    @Overwrite
    public String toString() {
        String text = this.eriperf$text;
        if (text == null) {
            text = this.namespace + ":" + this.path;
            this.eriperf$text = text;
        }
        return text;
    }
}
