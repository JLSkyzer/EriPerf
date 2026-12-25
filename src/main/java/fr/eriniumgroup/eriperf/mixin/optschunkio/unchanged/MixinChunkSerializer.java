package fr.eriniumgroup.eriperf.mixin.optschunkio.unchanged;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import fr.eriniumgroup.eriperf.opts.chunkio.ChunkReadAsWritten;
import fr.eriniumgroup.eriperf.opts.chunkio.UnchangedChunks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkSerializer.class)
public abstract class MixinChunkSerializer {
    /** A finished chunk comes back wrapped; this runs on whichever thread reads. */
    @ModifyReturnValue(method = "read", at = @At("RETURN"))
    private static ProtoChunk eriperf$noteAsWritten(ProtoChunk chunk, @Local(argsOnly = true) ChunkPos pos,
                                                    @Local(argsOnly = true) CompoundTag tag) {
        if (chunk instanceof ImposterProtoChunk full && UnchangedChunks.asWritten(tag, pos.x, pos.z)) {
            ((ChunkReadAsWritten) full.getWrapped()).eriperf$readAsWritten();
        }
        return chunk;
    }
}
