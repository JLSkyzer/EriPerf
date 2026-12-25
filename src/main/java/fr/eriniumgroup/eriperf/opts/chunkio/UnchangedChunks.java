package fr.eriniumgroup.eriperf.opts.chunkio;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * The game saves again every finished chunk it reads back, changed or not. A chunk whose stored data holds nothing that
 * the read converts, recomputes or hands to something alive would be written back as it is. Pending block and fluid
 * ticks and positions left to post-process stay as stored until consumed, which then marks the chunk.
 */
public final class UnchangedChunks {
    /** Put on a tag the game converted from an older version: it has to be written in its new form. */
    public static final String UPGRADED = "eriperf:upgraded";

    private UnchangedChunks() {
    }

    /** Whether the chunk read from this tag, stored at this place, can be left on disk as it is. */
    public static boolean asWritten(CompoundTag tag, int x, int z) {
        if (tag.getInt("xPos") != x || tag.getInt("zPos") != z || !tag.getBoolean("isLightOn")) {
            return false;
        }
        if (tag.getBoolean("shouldSave") || tag.contains(UPGRADED) || tag.contains("UpgradeData")
                || tag.contains("blending_data") || tag.contains("below_zero_retrogen")) {
            return false;
        }
        // Block entities, among others, change what they store without saying so.
        if (holds(tag, "block_entities") || holds(tag, "entities")) {
            return false;
        }
        // Mods' data, and structures whose count of references the game raises without marking the chunk.
        if (!tag.getCompound("ForgeCaps").isEmpty()
                || !tag.getCompound("structures").getCompound("starts").isEmpty()) {
            return false;
        }
        return true;
    }

    private static boolean holds(CompoundTag tag, String key) {
        return tag.get(key) instanceof ListTag list && !list.isEmpty();
    }
}
