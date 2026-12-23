package fr.eriniumgroup.eriperf.notickvd;

import it.unimi.dsi.fastutil.longs.LongSet;

/** What the distance manager of a level tells the rest of the game once it loads chunks that do not tick. */
public interface NoTickDistanceManager {
    LongSet eriperf$noTickOnlyChunks();
}
