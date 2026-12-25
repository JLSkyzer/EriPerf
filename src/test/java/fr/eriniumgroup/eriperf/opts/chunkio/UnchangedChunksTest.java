package fr.eriniumgroup.eriperf.opts.chunkio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class UnchangedChunksTest {
    /** What the game writes for a finished chunk of bare terrain, as far as the decision looks. */
    private static CompoundTag terrain() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("xPos", 4);
        tag.putInt("zPos", -7);
        tag.putBoolean("isLightOn", true);
        tag.put("block_entities", new ListTag());
        tag.put("block_ticks", new ListTag());
        tag.put("fluid_ticks", new ListTag());
        ListTag postProcessing = new ListTag();
        postProcessing.add(new ListTag());
        postProcessing.add(new ListTag());
        tag.put("PostProcessing", postProcessing);
        return tag;
    }

    private static boolean afterChanging(Consumer<CompoundTag> change) {
        CompoundTag tag = terrain();
        change.accept(tag);
        return UnchangedChunks.asWritten(tag, 4, -7);
    }

    private static ListTag one() {
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        return list;
    }

    @Test
    void bareTerrainWouldBeWrittenBackAsItIs() {
        assertTrue(UnchangedChunks.asWritten(terrain(), 4, -7));
        assertTrue(afterChanging(tag -> tag.put("ForgeCaps", new CompoundTag())));
    }

    @Test
    void lightToComputeAgainIsWritten() {
        assertFalse(afterChanging(tag -> tag.remove("isLightOn")));
        assertFalse(afterChanging(tag -> tag.putBoolean("isLightOn", false)));
    }

    @Test
    void dataTheGameAsksToSaveOrHasConvertedIsWritten() {
        assertFalse(afterChanging(tag -> tag.putBoolean("shouldSave", true)));
        assertFalse(afterChanging(tag -> tag.putBoolean(UnchangedChunks.UPGRADED, true)));
        assertFalse(afterChanging(tag -> tag.put("UpgradeData", new CompoundTag())));
        assertFalse(afterChanging(tag -> tag.put("blending_data", new CompoundTag())));
        assertFalse(afterChanging(tag -> tag.put("below_zero_retrogen", new CompoundTag())));
    }

    @Test
    void aChunkStoredAtTheWrongPlaceIsWritten() {
        assertFalse(UnchangedChunks.asWritten(terrain(), 5, -7));
        assertFalse(UnchangedChunks.asWritten(terrain(), 4, 7));
    }

    @Test
    void whatLivesInTheChunkIsWritten() {
        assertFalse(afterChanging(tag -> tag.put("block_entities", one())));
        assertFalse(afterChanging(tag -> tag.put("entities", one())));
        assertFalse(afterChanging(tag -> {
            CompoundTag starts = new CompoundTag();
            starts.put("minecraft:mineshaft", new CompoundTag());
            CompoundTag structures = new CompoundTag();
            structures.put("starts", starts);
            tag.put("structures", structures);
        }));
        assertFalse(afterChanging(tag -> {
            CompoundTag caps = new CompoundTag();
            caps.putInt("a:b", 1);
            tag.put("ForgeCaps", caps);
        }));
    }

    /** Kept on disk as it is until something consumes it, and that marks the chunk. */
    @Test
    void workStillPendingStaysOnDisk() {
        assertTrue(afterChanging(tag -> tag.put("block_ticks", one())));
        assertTrue(afterChanging(tag -> tag.put("fluid_ticks", one())));
        assertTrue(afterChanging(tag -> {
            ListTag section = new ListTag();
            section.add(net.minecraft.nbt.ShortTag.valueOf((short) 12));
            ListTag postProcessing = new ListTag();
            postProcessing.add(new ListTag());
            postProcessing.add(section);
            tag.put("PostProcessing", postProcessing);
        }));
    }
}
