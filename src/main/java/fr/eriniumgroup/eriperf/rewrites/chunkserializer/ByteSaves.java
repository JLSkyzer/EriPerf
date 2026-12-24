package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

/** Whether the chunk map can store a chunk written as bytes: asked before sending a save to a worker. */
public interface ByteSaves {
    /** Server thread. */
    boolean eriperf$savesAsBytes();
}
