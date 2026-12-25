package fr.eriniumgroup.eriperf.mixin.optschunkio.unchanged;

import fr.eriniumgroup.eriperf.opts.chunkio.ChunkReadAsWritten;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.SerializerGuard;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class MixinLevelChunk {
    /**
     * The last step of bringing a loaded chunk into the world, before mods hear of it: what they change then marks it
     * again. A mod that adds to saved chunks, or keeps data on this one, gets the write the game would have done.
     */
    @Inject(method = "registerTickContainerInLevel", at = @At("TAIL"))
    private void eriperf$keepWhatIsStored(ServerLevel level, CallbackInfo ci) {
        CompoundTag capabilities = ((LevelChunk) (Object) this).writeCapsToNBT();
        ((ChunkReadAsWritten) this).eriperf$keepStored(
                capabilities != null && !capabilities.isEmpty() || SerializerGuard.othersWatchSaves());
    }

    /** Consumes the positions stored for post-processing, without marking the chunk when nothing changes. */
    @Inject(method = "postProcessGeneration", at = @At("HEAD"))
    private void eriperf$postProcessingConsumed(CallbackInfo ci) {
        LevelChunk chunk = (LevelChunk) (Object) this;
        for (ShortList section : chunk.getPostProcessing()) {
            if (section != null && !section.isEmpty()) {
                chunk.setUnsaved(true);
                return;
            }
        }
    }
}
