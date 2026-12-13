package fr.eriniumgroup.eriperf.compare;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Différences entre deux mondes, par catégorie, sur un rectangle de chunks. */
public final class WorldDiff {
    /** Nombre de coordonnées citées par catégorie. */
    static final int EXAMPLES = 5;
    /**
     * Drapeaux qu'un morceau de structure écrit pendant la décoration : leur valeur sur disque dépend de l'ordre de
     * génération, le jeu seul varie. N'ajouter que des drapeaux relevés en comparant le jeu à lui-même.
     * {@code hps} : spawner d'un couloir de puits de mine déjà posé.
     */
    private static final Set<String> DECORATION_STATE = Set.of("hps");

    public enum Category {
        BLOCKS("blocs", "bloc(s)"),
        BIOMES("biomes", "cellule(s)"),
        HEIGHTMAPS("cartes de hauteur", "colonne(s)"),
        STRUCTURE_STARTS("départs de structures", "départ(s)"),
        REFERENCES("références de structures", "référence(s)"),
        BLOCK_ENTITIES("blocs-entités", "bloc(s)-entité(s)"),
        ENTITIES("entités", "entité(s)"),
        LIGHT("lumière", "valeur(s)");

        final String label;
        final String unit;

        Category(String label, String unit) {
            this.label = label;
            this.unit = unit;
        }
    }

    private final Map<Category, Set<String>> chunks = new EnumMap<>(Category.class);
    private final Map<Category, Long> elements = new EnumMap<>(Category.class);
    private final List<String> problems = new ArrayList<>();
    /** Les mondes comparés sont passés par la décoration. */
    private final boolean decorated;

    WorldDiff() {
        this(false);
    }

    WorldDiff(boolean decorated) {
        this.decorated = decorated;
        for (Category category : Category.values()) {
            chunks.put(category, new LinkedHashSet<>());
            elements.put(category, 0L);
        }
    }

    public static WorldDiff compare(Path worldA, Path worldB, ResourceLocation dimension, Area area) throws IOException {
        ChunkData.Source a = new ChunkData.Source(worldA, dimension);
        ChunkData.Source b = new ChunkData.Source(worldB, dimension);
        WorldDiff diff = new WorldDiff();
        for (int z = area.z0(); z <= area.z1(); z++) {
            for (int x = area.x0(); x <= area.x1(); x++) {
                String chunk = label(x, z);
                ChunkData first = load(a, x, z, "monde A", diff.problems);
                ChunkData second = load(b, x, z, "monde B", diff.problems);
                if (first != null && second != null) {
                    if (!first.status.equals(second.status)) {
                        diff.problems.add("chunk " + chunk + " : " + first.status + " contre " + second.status);
                    }
                    diff.add(chunk, first, second);
                }
            }
        }
        return diff;
    }

    static String label(int x, int z) {
        return "(" + x + "," + z + ")";
    }

    /** Le chunk, ou {@code null} après avoir noté pourquoi il ne peut pas être comparé. */
    static ChunkData load(ChunkData.Source source, int x, int z, String world, List<String> problems) {
        try {
            ChunkData data = source.read(x, z);
            if (data == null) {
                problems.add("chunk " + label(x, z) + " absent du " + world);
            }
            return data;
        } catch (IOException | RuntimeException e) {
            problems.add("chunk " + label(x, z) + " illisible dans le " + world + " : " + e.getMessage());
            return null;
        }
    }

    void add(String chunk, ChunkData a, ChunkData b) {
        count(Category.BLOCKS, chunk, sections(a.blocks, b.blocks, 4096));
        count(Category.BIOMES, chunk, sections(a.biomes, b.biomes, 64));
        count(Category.HEIGHTMAPS, chunk, heights(a.heightmaps, b.heightmaps));
        count(Category.STRUCTURE_STARTS, chunk, decorated
                ? differingKeys(withoutDecorationState(a.starts), withoutDecorationState(b.starts))
                : differingKeys(a.starts, b.starts));
        count(Category.REFERENCES, chunk, references(a.references, b.references));
        count(Category.BLOCK_ENTITIES, chunk, differingKeys(a.blockEntities, b.blockEntities));
        count(Category.ENTITIES, chunk, multiset(a.entities, b.entities));
        count(Category.LIGHT, chunk, light(a.light, b.light));
    }

    private void count(Category category, String chunk, long differences) {
        if (differences > 0) {
            chunks.get(category).add(chunk);
            elements.merge(category, differences, Long::sum);
        }
    }

    private static Map<String, CompoundTag> withoutDecorationState(Map<String, CompoundTag> starts) {
        Map<String, CompoundTag> copies = new HashMap<>();
        starts.forEach((id, start) -> {
            CompoundTag copy = start.copy();
            ListTag pieces = copy.getList("Children", Tag.TAG_COMPOUND);
            for (int i = 0; i < pieces.size(); i++) {
                DECORATION_STATE.forEach(pieces.getCompound(i)::remove);
            }
            copies.put(id, copy);
        });
        return copies;
    }

    private static <K> Set<K> union(Map<K, ?> a, Map<K, ?> b) {
        Set<K> keys = new HashSet<>(a.keySet());
        keys.addAll(b.keySet());
        return keys;
    }

    /** Une section présente d'un seul côté diffère en entier. */
    private static long sections(Map<Integer, String[]> a, Map<Integer, String[]> b, int size) {
        long total = 0;
        for (Integer y : union(a, b)) {
            String[] first = a.get(y);
            String[] second = b.get(y);
            if (first == null || second == null) {
                total += size;
                continue;
            }
            for (int i = 0; i < size; i++) {
                if (!first[i].equals(second[i])) {
                    total++;
                }
            }
        }
        return total;
    }

    private static long heights(Map<String, int[]> a, Map<String, int[]> b) {
        long total = 0;
        for (String name : union(a, b)) {
            int[] first = a.get(name);
            int[] second = b.get(name);
            if (first == null || second == null) {
                total += 256;
                continue;
            }
            for (int i = 0; i < first.length; i++) {
                if (first[i] != second[i]) {
                    total++;
                }
            }
        }
        return total;
    }

    private static <K> long differingKeys(Map<K, ?> a, Map<K, ?> b) {
        return union(a, b).stream().filter(key -> !Objects.equals(a.get(key), b.get(key))).count();
    }

    private static long references(Map<String, Set<Long>> a, Map<String, Set<Long>> b) {
        long total = 0;
        for (String id : union(a, b)) {
            Set<Long> first = a.getOrDefault(id, Collections.emptySet());
            Set<Long> second = b.getOrDefault(id, Collections.emptySet());
            total += first.stream().filter(position -> !second.contains(position)).count();
            total += second.stream().filter(position -> !first.contains(position)).count();
        }
        return total;
    }

    /** Une entité déplacée compte une fois, pas une fois de chaque côté. */
    private static long multiset(Map<String, Integer> a, Map<String, Integer> b) {
        long onlyA = 0;
        long onlyB = 0;
        for (String key : union(a, b)) {
            int difference = a.getOrDefault(key, 0) - b.getOrDefault(key, 0);
            if (difference > 0) {
                onlyA += difference;
            } else {
                onlyB -= difference;
            }
        }
        return Math.max(onlyA, onlyB);
    }

    /** Une couche absente vaut une couche à zéro. */
    private static long light(Map<String, byte[]> a, Map<String, byte[]> b) {
        byte[] empty = new byte[2048];
        long total = 0;
        for (String key : union(a, b)) {
            byte[] first = a.getOrDefault(key, empty);
            byte[] second = b.getOrDefault(key, empty);
            for (int i = 0; i < empty.length; i++) {
                int difference = first[i] ^ second[i];
                if ((difference & 0x0F) != 0) {
                    total++;
                }
                if ((difference & 0xF0) != 0) {
                    total++;
                }
            }
        }
        return total;
    }

    /** Nombre de chunks qui diffèrent. */
    public int chunks(Category category) {
        return chunks.get(category).size();
    }

    /** Coordonnées de tous les chunks qui diffèrent. */
    Set<String> chunkLabels(Category category) {
        return chunks.get(category);
    }

    /** Nombre d'éléments qui diffèrent (blocs, cellules, colonnes...). */
    public long elements(Category category) {
        return elements.get(category);
    }

    /** Quelques chunks qui diffèrent. */
    public List<String> examples(Category category) {
        return chunks.get(category).stream().limit(EXAMPLES).toList();
    }

    /** Chunks absents, illisibles ou à des états différents. */
    public List<String> problems() {
        return Collections.unmodifiableList(problems);
    }

    public boolean identical() {
        return problems.isEmpty() && elements.values().stream().allMatch(value -> value == 0);
    }
}
