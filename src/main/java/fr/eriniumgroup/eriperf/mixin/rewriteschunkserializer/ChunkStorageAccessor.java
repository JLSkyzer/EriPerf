package fr.eriniumgroup.eriperf.mixin.rewriteschunkserializer;

import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.levelgen.structure.LegacyStructureDataHandler;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkStorage.class)
public interface ChunkStorageAccessor {
    @Accessor("worker")
    IOWorker eriperf$rawWorker();

    @Nullable
    @Accessor("legacyStructureHandler")
    LegacyStructureDataHandler eriperf$legacyStructures();
}
