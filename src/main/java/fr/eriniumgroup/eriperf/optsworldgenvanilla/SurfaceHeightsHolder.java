package fr.eriniumgroup.eriperf.optsworldgenvanilla;

import org.jetbrains.annotations.Nullable;

/** A dimension's noise state, which the chunks generated with it share. */
public interface SurfaceHeightsHolder {
    /** The shared heights for chunks that go down their columns this way, or null if these go another way. */
    @Nullable
    SurfaceHeights eriperf$surfaceHeights(int minY, int height, int cellHeight);
}
