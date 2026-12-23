package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import net.minecraft.world.level.chunk.storage.IOWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.BitSet;
import java.util.concurrent.CompletableFuture;

@Mixin(IOWorker.class)
public interface IOWorkerInvoker {
    @Invoker("getOrCreateOldDataForRegion")
    CompletableFuture<BitSet> eriperf$oldChunksOfRegion(int regionX, int regionZ);
}
