package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import fr.eriniumgroup.eriperf.threading.chunkio.SaveInFlight;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jetbrains.annotations.Nullable;

/** What the chunk map already had prepared on a worker for the save it is finishing. */
public interface PreparedSaves {
    /** The off-thread save of this chunk being finished right now, or null when the save starts here. */
    @Nullable
    SaveInFlight eriperf$prepared(ChunkAccess chunk);
}
