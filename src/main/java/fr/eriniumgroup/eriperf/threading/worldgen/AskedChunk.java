package fr.eriniumgroup.eriperf.threading.worldgen;

import net.minecraft.server.level.ChunkHolder;
import org.jetbrains.annotations.Nullable;

/** A chunk whose next generation step is being asked for: its holder stays on it until the step starts. */
public interface AskedChunk {
    void eriperf$askedBy(ChunkHolder holder);

    /** The holder left by {@link #eriperf$askedBy}, once; null for a step some other code runs by itself. */
    @Nullable
    ChunkHolder eriperf$takeAsker();
}
