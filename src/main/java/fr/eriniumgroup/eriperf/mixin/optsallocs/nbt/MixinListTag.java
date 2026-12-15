/*
 * Ported from C2ME (c2me-opts-allocs), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsallocs.nbt;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagTypes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ListTag.class)
public class MixinListTag {
    @Shadow
    private byte type;
    @Shadow
    @Final
    private List<Tag> list;

    /**
     * @author ishland
     * @reason copy into a fastutil list
     */
    @Overwrite
    public ListTag copy() {
        Iterable<Tag> elements = TagTypes.getType(this.type).isValue()
                ? this.list : Iterables.transform(this.list, Tag::copy);
        List<Tag> copy = new ObjectArrayList<>(this.list.size());
        elements.forEach(copy::add);
        return new ListTag(copy, this.type);
    }

    @ModifyArg(method = "<init>()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/ListTag;<init>(Ljava/util/List;B)V"), index = 0)
    private static List<Tag> eriperf$fastList(List<Tag> list) {
        return new ObjectArrayList<>();
    }

    /** The {@code ArrayList} the game makes first is never used: do not build it. */
    @Redirect(method = "<init>()V", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Lists;newArrayList()Ljava/util/ArrayList;", remap = false))
    private static <E> ArrayList<E> eriperf$noArrayList() {
        return null;
    }
}
