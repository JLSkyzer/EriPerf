package fr.eriniumgroup.eriperf.compare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Chunk fabriqué pour les essais, au format écrit par le jeu en 1.20.1. Les bits sont tassés par la classe du jeu
 * ({@link SimpleBitStorage}), pour que le lecteur ne soit pas jugé contre son propre code.
 */
final class TestChunk {
    final int x;
    final int z;
    String status = "minecraft:full";
    long lastUpdate = 10;
    long inhabitedTime = 0;
    boolean reversePalettes = false;
    final Map<Integer, String[]> blocks = new LinkedHashMap<>();
    final Map<Integer, String[]> biomes = new LinkedHashMap<>();
    final Map<String, int[]> heightmaps = new LinkedHashMap<>();
    final Map<String, CompoundTag> starts = new LinkedHashMap<>();
    final Map<String, long[]> references = new LinkedHashMap<>();
    final List<CompoundTag> blockEntities = new ArrayList<>();
    final List<CompoundTag> protoEntities = new ArrayList<>();
    final Map<Integer, byte[]> blockLight = new LinkedHashMap<>();
    /** Section vers les positions à retraiter quand le chunk s'anime. */
    final Map<Integer, List<Short>> postProcessing = new LinkedHashMap<>();
    long[] carvingMask = new long[]{5};
    final List<CompoundTag> blockTicks = new ArrayList<>();
    final List<CompoundTag> fluidTicks = new ArrayList<>();
    /** Clés de premier niveau en plus, comme en ajoutent Forge ou un autre mod. */
    final CompoundTag extra = new CompoundTag();

    /** Deux sections : la moitié basse de la section 0 en pierre, le reste en air, biome plaines. */
    TestChunk(int x, int z) {
        this.x = x;
        this.z = z;
        for (int y = 0; y < 2; y++) {
            String[] states = new String[4096];
            Arrays.fill(states, "minecraft:air");
            blocks.put(y, states);
            String[] cells = new String[64];
            Arrays.fill(cells, "minecraft:plains");
            biomes.put(y, cells);
        }
        Arrays.fill(blocks.get(0), 0, 2048, "minecraft:stone");
        int[] surface = new int[256];
        Arrays.fill(surface, 72);
        heightmaps.put("MOTION_BLOCKING", surface.clone());
        heightmaps.put("WORLD_SURFACE", surface.clone());
    }

    TestChunk status(String value) {
        status = value;
        return this;
    }

    TestChunk block(int index, String state) {
        blocks.get(0)[index] = state;
        return this;
    }

    TestChunk biome(int index, String biome) {
        biomes.get(0)[index] = biome;
        return this;
    }

    static CompoundTag blockEntity(int x, int y, int z, String item) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        tag.putString("LootTable", item);
        return tag;
    }

    static CompoundTag tick(String id, int x, int y, int z, int delay) {
        CompoundTag tag = new CompoundTag();
        tag.putString("i", id);
        tag.putInt("p", 0);
        tag.putInt("t", delay);
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    static CompoundTag entity(String id, double x, double y, double z, int uuidSeed) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(x));
        pos.add(DoubleTag.valueOf(y));
        pos.add(DoubleTag.valueOf(z));
        tag.put("Pos", pos);
        tag.putIntArray("UUID", new int[]{uuidSeed, 1, 2, 3});
        return tag;
    }

    static CompoundTag start(String id, int chunkX, int chunkZ) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        tag.putInt("ChunkX", chunkX);
        tag.putInt("ChunkZ", chunkZ);
        tag.putInt("references", 0);
        tag.put("Children", new ListTag());
        return tag;
    }

    CompoundTag toNbt() {
        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", 3465);
        root.putInt("xPos", x);
        root.putInt("yPos", -4);
        root.putInt("zPos", z);
        root.putLong("LastUpdate", lastUpdate);
        root.putLong("InhabitedTime", inhabitedTime);
        root.putString("Status", status);

        ListTag sections = new ListTag();
        // Section de lumière seule sous le monde, comme en écrit le jeu.
        CompoundTag below = new CompoundTag();
        below.putByte("Y", (byte) -1);
        if (blockLight.containsKey(-1)) below.putByteArray("BlockLight", blockLight.get(-1));
        sections.add(below);
        for (Map.Entry<Integer, String[]> e : blocks.entrySet()) {
            int y = e.getKey();
            CompoundTag section = new CompoundTag();
            section.put("block_states", container(e.getValue(), true));
            section.put("biomes", container(biomes.get(y), false));
            if (blockLight.containsKey(y)) section.putByteArray("BlockLight", blockLight.get(y));
            section.putByte("Y", (byte) y);
            sections.add(section);
        }
        root.put("sections", sections);

        ListTag entitiesOfBlocks = new ListTag();
        entitiesOfBlocks.addAll(blockEntities);
        root.put("block_entities", entitiesOfBlocks);
        if (!status.equals("minecraft:full")) {
            ListTag list = new ListTag();
            list.addAll(protoEntities);
            root.put("entities", list);
        }

        CompoundTag maps = new CompoundTag();
        heightmaps.forEach((name, values) -> {
            SimpleBitStorage storage = new SimpleBitStorage(9, 256);
            for (int i = 0; i < 256; i++) storage.set(i, values[i]);
            maps.putLongArray(name, storage.getRaw());
        });
        root.put("Heightmaps", maps);

        CompoundTag structures = new CompoundTag();
        CompoundTag startsTag = new CompoundTag();
        starts.forEach(startsTag::put);
        CompoundTag referencesTag = new CompoundTag();
        references.forEach(referencesTag::putLongArray);
        structures.put("starts", startsTag);
        structures.put("References", referencesTag);
        root.put("structures", structures);

        ListTag marks = new ListTag();
        for (int section = 0; section < 24; section++) {
            ListTag positions = new ListTag();
            for (short position : postProcessing.getOrDefault(section, List.of())) {
                positions.add(ShortTag.valueOf(position));
            }
            marks.add(positions);
        }
        root.put("PostProcessing", marks);
        ListTag blocksToTick = new ListTag();
        blocksToTick.addAll(blockTicks);
        root.put("block_ticks", blocksToTick);
        ListTag fluidsToTick = new ListTag();
        fluidsToTick.addAll(fluidTicks);
        root.put("fluid_ticks", fluidsToTick);
        if (status.equals("minecraft:carvers")) {
            CompoundTag masks = new CompoundTag();
            masks.putLongArray("AIR", carvingMask);
            root.put("CarvingMasks", masks);
        }
        extra.getAllKeys().forEach(key -> root.put(key, extra.get(key).copy()));
        return root;
    }

    private CompoundTag container(String[] values, boolean isBlocks) {
        List<String> palette = new ArrayList<>(new LinkedHashSet<>(Arrays.asList(values)));
        if (reversePalettes) Collections.reverse(palette);
        ListTag paletteTag = new ListTag();
        for (String name : palette) paletteTag.add(isBlocks ? state(name) : StringTag.valueOf(name));
        CompoundTag tag = new CompoundTag();
        tag.put("palette", paletteTag);
        if (palette.size() > 1) {
            int bits = Mth.ceillog2(palette.size());
            if (isBlocks) bits = Math.max(4, bits);
            SimpleBitStorage storage = new SimpleBitStorage(bits, values.length);
            for (int i = 0; i < values.length; i++) storage.set(i, palette.indexOf(values[i]));
            tag.putLongArray("data", storage.getRaw());
        }
        return tag;
    }

    /** « minecraft:oak_log[axis=y] » vers {Name, Properties}. */
    private static CompoundTag state(String text) {
        CompoundTag tag = new CompoundTag();
        int bracket = text.indexOf('[');
        tag.putString("Name", bracket < 0 ? text : text.substring(0, bracket));
        if (bracket >= 0) {
            CompoundTag properties = new CompoundTag();
            for (String pair : text.substring(bracket + 1, text.length() - 1).split(",")) {
                String[] parts = pair.split("=");
                properties.putString(parts[0], parts[1]);
            }
            tag.put("Properties", properties);
        }
        return tag;
    }
}
