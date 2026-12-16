/*
 * Ported from C2ME (c2me-rewrites-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.rewriteschunkio;

import fr.eriniumgroup.eriperf.rewrites.chunkio.StorageIOWorker;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.file.Path;

/** The points-of-interest storage makes its own {@link IOWorker}; it gets ours. */
@Mixin(SectionStorage.class)
public class MixinSectionStorage {
    @Redirect(method = "<init>", at = @At(value = "NEW", target = "net/minecraft/world/level/chunk/storage/IOWorker"))
    private IOWorker eriperf$replaceWorker(Path directory, boolean sync, String name) {
        return new StorageIOWorker(directory, sync, name);
    }
}
