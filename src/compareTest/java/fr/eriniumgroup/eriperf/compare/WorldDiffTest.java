package fr.eriniumgroup.eriperf.compare;

import fr.eriniumgroup.eriperf.compare.WorldDiff.Category;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldDiffTest {
    static final ResourceLocation OVERWORLD = ResourceLocation.tryParse("minecraft:overworld");
    static final ResourceLocation NETHER = ResourceLocation.tryParse("minecraft:the_nether");

    @TempDir
    Path dir;

    private WorldDiff compare(TestWorld a, TestWorld b) throws IOException {
        return WorldDiff.compare(a.root, b.root, OVERWORLD, TestWorld.AREA);
    }

    private static void assertOnly(WorldDiff diff, Category changed, int chunks, long elements) {
        for (Category category : Category.values()) {
            assertEquals(category == changed ? chunks : 0, diff.chunks(category), "chunks de " + category);
            assertEquals(category == changed ? elements : 0, diff.elements(category), "éléments de " + category);
        }
    }

    @Test
    void identicalWorldsHaveNoDifference() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> chunks.forEach(c -> {
            c.lastUpdate = 999;
            c.inhabitedTime = 12;
        }));

        WorldDiff diff = compare(a, b);

        assertEquals(List.of(), diff.problems());
        assertTrue(diff.identical());
        for (Category category : Category.values()) assertEquals(0, diff.elements(category), category.name());
    }

    @Test
    void oneChangedBlockIsCountedOnce() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> chunks.get(0).block(4095, "minecraft:dirt"));

        WorldDiff diff = compare(a, b);

        assertFalse(diff.identical());
        assertOnly(diff, Category.BLOCKS, 1, 1);
        assertEquals(List.of("(-1,0)"), diff.examples(Category.BLOCKS));
    }

    @Test
    void paletteOrderIsNotADifference() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"), chunks -> chunks.get(1).block(3000, "minecraft:dirt"));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> {
            chunks.get(1).block(3000, "minecraft:dirt");
            chunks.get(1).reversePalettes = true;
        });

        assertTrue(compare(a, b).identical());
    }

    @Test
    void largePaletteIsDecoded() throws IOException {
        // Plus de 16 états : le tassage passe à 5 bits, des valeurs ne remplissent plus un long entier.
        TestWorld a = TestWorld.standard(dir.resolve("a"), chunks -> {
            for (int i = 0; i < 40; i++) chunks.get(0).block(i, "minecraft:wool_" + i);
        });
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> {
            for (int i = 0; i < 40; i++) chunks.get(0).block(i, "minecraft:wool_" + i);
            chunks.get(0).block(13, "minecraft:wool_14");
            chunks.get(0).reversePalettes = true;
        });

        assertOnly(compare(a, b), Category.BLOCKS, 1, 1);
    }

    @Test
    void blockStatePropertiesAreCompared() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"),
                chunks -> chunks.get(0).block(0, "minecraft:oak_log[axis=y]"));
        TestWorld b = TestWorld.standard(dir.resolve("b"),
                chunks -> chunks.get(0).block(0, "minecraft:oak_log[axis=x]"));

        assertOnly(compare(a, b), Category.BLOCKS, 1, 1);
    }

    @Test
    void referenceOrderIsIgnored() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"), chunks -> {
            chunks.get(0).references.put("minecraft:village", new long[]{1, 2, 3});
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16, 4, 0, "a"));
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-15, 4, 0, "b"));
        }).putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 1, 70, 1, 1),
                TestChunk.entity("minecraft:cow", 2, 70, 2, 2)));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> {
            chunks.get(0).references.put("minecraft:village", new long[]{3, 1, 2});
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-15, 4, 0, "b"));
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16, 4, 0, "a"));
        }).putEntities(0, 0, List.of(TestChunk.entity("minecraft:cow", 2, 70, 2, 77),
                TestChunk.entity("minecraft:pig", 1, 70, 1, 88)));

        assertTrue(compare(a, b).identical());
    }

    @Test
    void eachCategoryIsCountedSeparately() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"), chunks -> {
            chunks.get(0).references.put("minecraft:village", new long[]{1, 2});
            chunks.get(0).starts.put("minecraft:mansion", TestChunk.start("minecraft:mansion", -1, 0));
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16, 4, 0, "a"));
        });
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> {
            chunks.get(0).references.put("minecraft:village", new long[]{1});
            chunks.get(0).starts.put("minecraft:mansion", TestChunk.start("minecraft:mansion", -1, 1));
            chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16, 4, 0, "autre"));
            chunks.get(0).biome(5, "minecraft:desert");
            chunks.get(0).heightmaps.get("WORLD_SURFACE")[17] = 73;
            chunks.get(0).heightmaps.get("WORLD_SURFACE")[255] = 73;
        });

        WorldDiff diff = compare(a, b);

        assertEquals(0, diff.elements(Category.BLOCKS));
        assertEquals(1, diff.elements(Category.BIOMES));
        assertEquals(2, diff.elements(Category.HEIGHTMAPS));
        assertEquals(1, diff.elements(Category.STRUCTURE_STARTS));
        assertEquals(1, diff.elements(Category.REFERENCES));
        assertEquals(1, diff.elements(Category.BLOCK_ENTITIES));
    }

    @Test
    void entitiesAndLightAreReported() throws IOException {
        byte[] dark = new byte[2048];
        byte[] lit = new byte[2048];
        lit[0] = 0x0F;
        lit[9] = 0x21;
        TestWorld a = TestWorld.standard(dir.resolve("a"), chunks -> chunks.get(0).blockLight.put(0, dark))
                .putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 1, 70, 1, 1)));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> chunks.get(0).blockLight.put(0, lit))
                .putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 5, 70, 1, 1)));

        WorldDiff diff = compare(a, b);

        assertEquals(1, diff.elements(Category.ENTITIES));
        assertEquals(1, diff.chunks(Category.ENTITIES));
        assertEquals(3, diff.elements(Category.LIGHT));
        assertEquals(1, diff.chunks(Category.LIGHT));
        assertEquals(0, diff.elements(Category.BLOCKS));
    }

    @Test
    void netherIsReadFromItsOwnFolder() throws IOException {
        TestWorld a = new TestWorld(dir.resolve("a")).put("DIM-1", new TestChunk(0, 0));
        TestWorld b = new TestWorld(dir.resolve("b")).put("DIM-1", new TestChunk(0, 0).block(0, "minecraft:dirt"));

        WorldDiff diff = WorldDiff.compare(a.root, b.root, NETHER, new Area(0, 0, 0, 0));

        assertEquals(List.of(), diff.problems());
        assertEquals(1, diff.elements(Category.BLOCKS));
    }

    @Test
    void unknownDimensionIsRefused() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"));

        assertThrows(IllegalArgumentException.class, () -> WorldDiff.compare(a.root, b.root,
                ResourceLocation.tryParse("autre:dimension"), TestWorld.AREA));
    }

    @Test
    void absentChunksAreNeverIdentical() throws IOException {
        TestWorld a = new TestWorld(dir.resolve("a"));
        TestWorld b = new TestWorld(dir.resolve("b"));

        WorldDiff diff = compare(a, b);

        assertFalse(diff.identical());
        assertFalse(diff.problems().isEmpty());
    }

    @Test
    void differentStatusIsNeverIdentical() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"), chunks -> chunks.get(0).status("minecraft:light"));

        assertFalse(compare(a, b).identical());
    }

    @Test
    void corruptedChunkIsAProblemNotACrash() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"));
        try (RandomAccessFile file = new RandomAccessFile(b.root.resolve("region/r.0.0.mca").toFile(), "rw")) {
            file.seek(8192 + 5);
            byte[] garbage = new byte[40];
            Arrays.fill(garbage, (byte) 0x5A);
            file.write(garbage);
        }

        WorldDiff diff = compare(a, b);

        assertFalse(diff.identical());
        assertEquals(1, diff.problems().size(), diff.problems().toString());
    }

    @Test
    void comparingNeverWritesIntoTheWorlds() throws IOException {
        TestWorld a = TestWorld.standard(dir.resolve("a"));
        TestWorld b = TestWorld.standard(dir.resolve("b"));
        Path region = a.root.resolve("region/r.0.0.mca");
        byte[] before = Files.readAllBytes(region);
        FileTime old = FileTime.fromMillis(1_000_000);
        Files.setLastModifiedTime(region, old);

        compare(a, b);

        assertArrayEquals(before, Files.readAllBytes(region));
        assertEquals(old, Files.getLastModifiedTime(region));
    }
}
