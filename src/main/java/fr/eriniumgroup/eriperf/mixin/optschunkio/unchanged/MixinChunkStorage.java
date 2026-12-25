package fr.eriniumgroup.eriperf.mixin.optschunkio.unchanged;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import fr.eriniumgroup.eriperf.opts.chunkio.UnchangedChunks;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Optional;
import java.util.function.Supplier;

@Mixin(ChunkStorage.class)
public abstract class MixinChunkStorage {
    @WrapMethod(method = "upgradeChunkTag")
    private CompoundTag eriperf$noteConversion(ResourceKey<Level> level, Supplier<DimensionDataStorage> storage,
                                               CompoundTag tag, Optional<ResourceKey<?>> generator,
                                               Operation<CompoundTag> original) {
        boolean old = ChunkStorage.getVersion(tag) != SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        CompoundTag upgraded = original.call(level, storage, tag, generator);
        if (old) {
            upgraded.putBoolean(UnchangedChunks.UPGRADED, true);
        }
        return upgraded;
    }
}
