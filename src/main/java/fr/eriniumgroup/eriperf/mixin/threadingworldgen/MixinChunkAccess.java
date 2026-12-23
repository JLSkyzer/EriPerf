package fr.eriniumgroup.eriperf.mixin.threadingworldgen;

import fr.eriniumgroup.eriperf.threading.worldgen.AskedChunk;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ChunkAccess.class)
public abstract class MixinChunkAccess implements AskedChunk {
    @Unique
    private volatile ChunkHolder eriperf$asker;

    @Override
    public void eriperf$askedBy(ChunkHolder holder) {
        this.eriperf$asker = holder;
    }

    @Override
    public ChunkHolder eriperf$takeAsker() {
        ChunkHolder asker = this.eriperf$asker;
        this.eriperf$asker = null;
        return asker;
    }
}
