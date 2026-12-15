/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.nbt;

import java.util.HashMap;
import java.util.Map;

import com.google.common.collect.Maps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The map of a compound is a fastutil map. Its keys come back in another order than a {@code HashMap}'s: nothing in
 * the game depends on it (text forms sort the keys), but the bytes of a saved chunk list them in that order.
 */
@Mixin(CompoundTag.class)
public class MixinCompoundTag {
    @Shadow
    @Final
    private Map<String, Tag> tags;

    /**
     * @author ishland
     * @reason copy into a fastutil map
     */
    @Overwrite
    public CompoundTag copy() {
        Map<String, Tag> map = new Object2ObjectOpenHashMap<>(Maps.transformValues(this.tags, Tag::copy));
        return new CompoundTag(map);
    }

    @ModifyArg(method = "<init>()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;<init>(Ljava/util/Map;)V"), index = 0)
    private static Map<String, Tag> eriperf$fastMap(Map<String, Tag> map) {
        return new Object2ObjectOpenHashMap<>();
    }

    /** The {@code HashMap} the game makes first is never used: do not build it. */
    @Redirect(method = "<init>()V", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Maps;newHashMap()Ljava/util/HashMap;", remap = false))
    private static <K, V> HashMap<K, V> eriperf$noHashMap() {
        return null;
    }
}
