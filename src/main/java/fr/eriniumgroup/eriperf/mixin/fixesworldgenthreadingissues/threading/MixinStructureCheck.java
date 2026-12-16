/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.threading;

import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMaps;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureCheck.class)
public class MixinStructureCheck {
    @Mutable
    @Shadow
    @Final
    private Long2ObjectMap<Object2IntMap<Structure>> loadedChunks;
    @Mutable
    @Shadow
    @Final
    private Map<Structure, Long2BooleanMap> featureChecks;

    @Unique
    private Object eriperf$mapMutex = new Object();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$synchronizeMaps(CallbackInfo ci) {
        this.eriperf$mapMutex = new Object();
        this.loadedChunks = Long2ObjectMaps.synchronize(this.loadedChunks);
        this.featureChecks = Object2ObjectMaps.synchronize(new Object2ObjectOpenHashMap<>(), this.eriperf$mapMutex);
    }

    /** Walks the per-structure maps under the lock of {@code featureChecks}, and drops those that became empty. */
    @Redirect(method = "storeFullResults", at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"))
    private void eriperf$walkUnderTheLock(Collection<Long2BooleanMap> instance, Consumer<Long2BooleanMap> consumer) {
        synchronized (this.eriperf$mapMutex) {
            Iterator<Long2BooleanMap> iterator = instance.iterator();
            while (iterator.hasNext()) {
                Long2BooleanMap next = iterator.next();
                consumer.accept(next);
                if (next.isEmpty()) {
                    iterator.remove();
                }
            }
        }
    }
}
