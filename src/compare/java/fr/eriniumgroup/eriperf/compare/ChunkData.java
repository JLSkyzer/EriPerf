package fr.eriniumgroup.eriperf.compare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Ce qui est comparé d'un chunk, décodé. Seuls les champs qui dépendent du temps ({@code LastUpdate},
 * {@code InhabitedTime}) sont ignorés : une clé que ce lecteur ne connaît pas est comparée telle quelle.
 */
final class ChunkData {
    private static final int BLOCKS_PER_SECTION = 4096;
    private static final int BIOMES_PER_SECTION = 64;
    private static final int COLUMNS = 256;
    private static final int LIGHT_BYTES = 2048;
    /** Clés décodées à part, puis les deux qui dépendent du temps. Toutes les autres vont dans {@link #other}. */
    private static final Set<String> CHUNK_KEYS = Set.of("Status", "sections", "Heightmaps", "structures",
            "block_entities", "entities", "PostProcessing", "CarvingMasks", "block_ticks", "fluid_ticks",
            "LastUpdate", "InhabitedTime");
    private static final Set<String> SECTION_KEYS = Set.of("Y", "block_states", "biomes", "BlockLight", "SkyLight");
    private static final Set<String> STRUCTURE_KEYS = Set.of("starts", "References");

    String status;
    /** Section (Y) vers ses 4096 états, palette décodée. */
    final Map<Integer, String[]> blocks = new HashMap<>();
    /** Section (Y) vers ses 64 cellules de biome. */
    final Map<Integer, String[]> biomes = new HashMap<>();
    final Map<String, int[]> heightmaps = new HashMap<>();
    final Map<String, CompoundTag> starts = new HashMap<>();
    final Map<String, Set<Long>> references = new HashMap<>();
    /** Position vers le contenu des blocs-entités qui s'y trouvent. */
    final Map<String, List<String>> blockEntities = new HashMap<>();
    /** Type et bloc occupé vers le nombre d'entités. */
    final Map<String, Integer> entities = new HashMap<>();
    /** Couche de lumière et section vers ses 2048 octets. */
    final Map<String, byte[]> light = new HashMap<>();
    /** Entités entières, identifiant compris : pour relire un monde enregistré. */
    final Map<String, Integer> exactEntities = new HashMap<>();
    /** Section et position à retraiter quand le chunk s'anime (nappes, fluides). */
    final Map<String, Integer> postProcessing = new HashMap<>();
    final Map<String, long[]> carvingMasks = new HashMap<>();
    /** Ticks programmés, sans le délai restant, qui dépend de l'heure de l'enregistrement. */
    final Map<String, Integer> ticks = new HashMap<>();
    final Map<String, Integer> exactTicks = new HashMap<>();
    /** Tout le reste du chunk, par clé. */
    final Map<String, Tag> other = new HashMap<>();
    /** Nombre de blocs de chaque état dans le chunk. */
    final Map<String, Integer> stateCounts = new HashMap<>();
    /** Nombre de blocs-entités de chaque forme : type et clés présentes. */
    final Map<String, Integer> blockEntityShapes = new HashMap<>();

    /** Les fichiers d'un monde pour une dimension. */
    static final class Source {
        private final RegionReader chunks;
        private final RegionReader entities;

        Source(Path world, ResourceLocation dimension) {
            if (!Files.isDirectory(world)) {
                throw new IllegalArgumentException("monde introuvable : " + world);
            }
            Path folder = switch (dimension.toString()) {
                case "minecraft:overworld" -> world;
                case "minecraft:the_nether" -> world.resolve("DIM-1");
                case "minecraft:the_end" -> world.resolve("DIM1");
                default -> throw new IllegalArgumentException("dimension non prise en charge : " + dimension);
            };
            chunks = new RegionReader(folder.resolve("region"));
            entities = new RegionReader(folder.resolve("entities"));
        }

        /** Le chunk décodé, ou {@code null} s'il n'existe pas. */
        ChunkData read(int x, int z) throws IOException {
            CompoundTag tag = chunks.read(x, z);
            if (tag == null) {
                return null;
            }
            ChunkData data = decode(tag);
            // Les entités d'un chunk terminé sont dans leur propre dossier ; celles d'un chunk inachevé, avec lui.
            CompoundTag stored = entities.read(x, z);
            if (stored != null) {
                data.addEntities(stored.getList("Entities", Tag.TAG_COMPOUND));
            }
            return data;
        }
    }

    private static ChunkData decode(CompoundTag tag) throws IOException {
        ChunkData data = new ChunkData();
        data.status = tag.getString("Status");
        if (data.status.isEmpty() || !tag.contains("structures", Tag.TAG_COMPOUND)) {
            throw new IOException("ce n'est pas un chunk de la version attendue (Status ou structures absent)");
        }

        ListTag sections = tag.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.getCompound(i);
            int y = section.getByte("Y");
            if (section.contains("block_states", Tag.TAG_COMPOUND)) {
                String[] states = unpack(section.getCompound("block_states"), BLOCKS_PER_SECTION, true);
                data.blocks.put(y, states);
                data.countStates(states);
            }
            for (String key : section.getAllKeys()) {
                if (!SECTION_KEYS.contains(key)) {
                    data.other.put("section " + y + " " + key, section.get(key));
                }
            }
            if (section.contains("biomes", Tag.TAG_COMPOUND)) {
                data.biomes.put(y, unpack(section.getCompound("biomes"), BIOMES_PER_SECTION, false));
            }
            for (String layer : new String[]{"BlockLight", "SkyLight"}) {
                if (section.contains(layer, Tag.TAG_BYTE_ARRAY)) {
                    byte[] bytes = section.getByteArray(layer);
                    if (bytes.length != LIGHT_BYTES) {
                        throw new IOException(layer + " de taille " + bytes.length);
                    }
                    data.light.put(layer + " " + y, bytes);
                }
            }
        }
        // Sans ce contrôle, deux mondes écrits dans un format inconnu paraîtraient identiques.
        if (data.blocks.isEmpty() || data.biomes.isEmpty()) {
            throw new IOException("aucune section de blocs ou de biomes");
        }

        CompoundTag maps = tag.getCompound("Heightmaps");
        for (String name : maps.getAllKeys()) {
            data.heightmaps.put(name, unpackHeights(maps.getLongArray(name)));
        }

        CompoundTag structures = tag.getCompound("structures");
        CompoundTag starts = structures.getCompound("starts");
        for (String id : starts.getAllKeys()) {
            data.starts.put(id, starts.getCompound(id));
        }
        CompoundTag references = structures.getCompound("References");
        for (String id : references.getAllKeys()) {
            Set<Long> positions = new HashSet<>();
            for (long position : references.getLongArray(id)) {
                positions.add(position);
            }
            data.references.put(id, positions);
        }
        for (String key : structures.getAllKeys()) {
            if (!STRUCTURE_KEYS.contains(key)) {
                data.other.put("structures " + key, structures.get(key));
            }
        }

        ListTag blockEntities = tag.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < blockEntities.size(); i++) {
            CompoundTag entity = blockEntities.getCompound(i);
            String position = entity.getInt("x") + " " + entity.getInt("y") + " " + entity.getInt("z");
            List<String> there = data.blockEntities.computeIfAbsent(position, key -> new ArrayList<>(1));
            // La forme texte d'un tag trie ses clés : elle ne dépend pas de l'ordre d'écriture.
            there.add(entity.toString());
            Collections.sort(there);
            data.blockEntityShapes.merge(entity.getString("id") + new TreeSet<>(entity.getAllKeys()), 1, Integer::sum);
        }

        data.addEntities(tag.getList("entities", Tag.TAG_COMPOUND));
        data.addPostProcessing(tag.getList("PostProcessing", Tag.TAG_LIST));
        CompoundTag masks = tag.getCompound("CarvingMasks");
        for (String name : masks.getAllKeys()) {
            data.carvingMasks.put(name, masks.getLongArray(name));
        }
        data.addTicks("bloc", tag.getList("block_ticks", Tag.TAG_COMPOUND));
        data.addTicks("fluide", tag.getList("fluid_ticks", Tag.TAG_COMPOUND));
        for (String key : tag.getAllKeys()) {
            if (!CHUNK_KEYS.contains(key)) {
                data.other.put(key, tag.get(key));
            }
        }
        return data;
    }

    private void countStates(String[] states) {
        // Les valeurs d'une palette sont des chaînes uniques : des suites identiques se comptent d'un coup.
        for (int from = 0, i = 1; i <= states.length; i++) {
            if (i == states.length || states[i] != states[from]) {
                stateCounts.merge(states[from], i - from, Integer::sum);
                from = i;
            }
        }
    }

    private void addPostProcessing(ListTag sections) {
        for (int section = 0; section < sections.size(); section++) {
            ListTag positions = sections.getList(section);
            for (int i = 0; i < positions.size(); i++) {
                postProcessing.merge(section + " " + positions.getShort(i), 1, Integer::sum);
            }
        }
    }

    private void addTicks(String kind, ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tick = list.getCompound(i);
            String key = kind + " " + tick.getString("i") + " " + tick.getInt("x") + " " + tick.getInt("y") + " "
                    + tick.getInt("z") + " " + tick.getInt("p");
            ticks.merge(key, 1, Integer::sum);
            exactTicks.merge(key + " " + tick.getInt("t"), 1, Integer::sum);
        }
    }

    private void addEntities(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            exactEntities.merge(list.getCompound(i).toString(), 1, Integer::sum);
        }
        addKinds(list);
    }

    /**
     * Une entité est reconnue à son type et au bloc qu'elle occupe : son identifiant unique et ses tirages sans
     * graine changent à chaque génération.
     */
    private void addKinds(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entity = list.getCompound(i);
            ListTag position = entity.getList("Pos", Tag.TAG_DOUBLE);
            String key = entity.getString("id") + " " + Mth.floor(position.getDouble(0)) + " "
                    + Mth.floor(position.getDouble(1)) + " " + Mth.floor(position.getDouble(2));
            entities.merge(key, 1, Integer::sum);
            addKinds(entity.getList("Passengers", Tag.TAG_COMPOUND));
        }
    }

    /** Décode un conteneur à palette tel que le jeu l'écrit en 1.20.1. */
    private static String[] unpack(CompoundTag container, int size, boolean isBlocks) throws IOException {
        ListTag palette = container.getList("palette", isBlocks ? Tag.TAG_COMPOUND : Tag.TAG_STRING);
        if (palette.isEmpty()) {
            throw new IOException("palette vide");
        }
        String[] names = new String[palette.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = (isBlocks ? stateName(palette.getCompound(i)) : palette.getString(i)).intern();
        }
        String[] values = new String[size];
        if (names.length == 1) {
            Arrays.fill(values, names[0]);
            return values;
        }
        int bits = Mth.ceillog2(names.length);
        if (isBlocks) {
            bits = Math.max(4, bits);
        }
        int[] indexes = unpackBits(container.getLongArray("data"), bits, size);
        for (int i = 0; i < size; i++) {
            if (indexes[i] >= names.length) {
                throw new IOException("indice hors de la palette");
            }
            values[i] = names[indexes[i]];
        }
        return values;
    }

    private static String stateName(CompoundTag state) {
        String name = state.getString("Name");
        CompoundTag properties = state.getCompound("Properties");
        if (properties.isEmpty()) {
            return name;
        }
        StringBuilder text = new StringBuilder(name).append('[');
        properties.getAllKeys().stream().sorted()
                .forEach(key -> text.append(key).append('=').append(properties.getString(key)).append(','));
        text.setCharAt(text.length() - 1, ']');
        return text.toString();
    }

    /** La largeur d'une hauteur dépend de la hauteur de la dimension : elle se déduit de la longueur du tableau. */
    private static int[] unpackHeights(long[] data) throws IOException {
        for (int bits = 1; bits <= 16; bits++) {
            if (longsFor(bits, COLUMNS) == data.length) {
                return unpackBits(data, bits, COLUMNS);
            }
        }
        throw new IOException("carte de hauteur de taille " + data.length);
    }

    private static int longsFor(int bits, int size) {
        int perLong = Long.SIZE / bits;
        return (size + perLong - 1) / perLong;
    }

    /** Les valeurs ne sont jamais à cheval sur deux longs. */
    private static int[] unpackBits(long[] data, int bits, int size) throws IOException {
        if (data.length != longsFor(bits, size)) {
            throw new IOException("données de " + data.length + " longs pour " + size + " valeurs de " + bits + " bits");
        }
        int perLong = Long.SIZE / bits;
        long mask = (1L << bits) - 1;
        int[] values = new int[size];
        for (int i = 0; i < size; i++) {
            values[i] = (int) ((data[i / perLong] >>> (i % perLong * bits)) & mask);
        }
        return values;
    }
}
