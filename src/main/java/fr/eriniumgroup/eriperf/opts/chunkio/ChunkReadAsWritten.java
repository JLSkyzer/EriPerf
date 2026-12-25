package fr.eriniumgroup.eriperf.opts.chunkio;

/** A finished chunk built from stored data that the game would only write back as it is. */
public interface ChunkReadAsWritten {
    void eriperf$readAsWritten();

    /** Once the chunk is in the world: forgets that the read marked it as changed, if nothing else asks for a write. */
    void eriperf$keepStored(boolean somethingElseToSave);
}
