package fr.eriniumgroup.eriperf.compare;

import fr.eriniumgroup.eriperf.compare.Verdict.Snapshot;
import fr.eriniumgroup.eriperf.compare.WorldDiff.Category;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerdictTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.tryParse("minecraft:overworld");

    @TempDir
    Path dir;

    /**
     * Trois références qui diffèrent entre elles comme le jeu contre lui-même : au plus 2 blocs (entre la deuxième
     * et la troisième), rien ailleurs.
     */
    private List<Path> references;

    @BeforeEach
    void makeReferences() throws IOException {
        references = List.of(
                world("r1", chunks -> {
                }),
                world("r2", chunks -> chunks.get(0).block(4095, "minecraft:dirt")),
                world("r3", chunks -> chunks.get(0).block(4094, "minecraft:dirt")));
    }

    private Path world(String name, Consumer<List<TestChunk>> change) throws IOException {
        return TestWorld.standard(dir.resolve(name), change).root;
    }

    private Verdict full(Path candidate) throws IOException {
        return Verdict.judge(Snapshot.FULL, references, candidate, OVERWORLD, TestWorld.AREA);
    }

    private Verdict carvers(Path reference, Path candidate) throws IOException {
        return Verdict.judge(Snapshot.CARVERS, List.of(reference), candidate, OVERWORLD, TestWorld.AREA);
    }

    /** Monde de l'instantané CARVERS : mêmes chunks, arrêtés avant les décorations. */
    private Path carversWorld(String name, Consumer<List<TestChunk>> change) throws IOException {
        return world(name, chunks -> {
            chunks.forEach(c -> c.status("minecraft:carvers"));
            change.accept(chunks);
        });
    }

    @Test
    void candidateWithinReferenceNoisePasses() throws IOException {
        // Deux blocs que personne d'autre n'a changés : autant que les références entre elles.
        Path candidate = world("c", chunks -> chunks.get(0).block(4000, "minecraft:dirt").block(4001, "minecraft:dirt"));

        Verdict verdict = full(candidate);

        assertTrue(verdict.passed(), verdict.report());
        assertEquals(2, verdict.result(Category.BLOCKS).elements());
        assertEquals(2, verdict.result(Category.BLOCKS).tolerated());
    }

    @Test
    void candidateOutsideReferenceNoiseFails() throws IOException {
        Path candidate = world("c", chunks -> chunks.get(0)
                .block(4000, "minecraft:dirt").block(4001, "minecraft:dirt").block(4002, "minecraft:dirt"));

        Verdict verdict = full(candidate);

        assertFalse(verdict.passed(), verdict.report());
        assertFalse(verdict.result(Category.BLOCKS).passed());
        assertEquals(3, verdict.result(Category.BLOCKS).elements());
        assertEquals(List.of("(-1,0)"), verdict.result(Category.BLOCKS).examples());
    }

    @Test
    void noiseIsMeasuredAgainstTheClosestReference() throws IOException {
        // Trois blocs d'écart avec la première référence, deux avec la troisième.
        Path candidate = world("c", chunks -> chunks.get(0)
                .block(4094, "minecraft:dirt").block(4001, "minecraft:dirt").block(4002, "minecraft:dirt"));

        Verdict verdict = full(candidate);

        assertTrue(verdict.passed(), verdict.report());
        assertEquals(2, verdict.result(Category.BLOCKS).elements());
    }

    @Test
    void heightmapsAndBlockEntitiesHaveTheirOwnNoise() throws IOException {
        Path heights = world("h", chunks -> chunks.get(0).heightmaps.get("WORLD_SURFACE")[0] = 90);
        Path chest = world("b", chunks -> chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16, 4, 0, "a")));

        assertFalse(full(heights).result(Category.HEIGHTMAPS).passed());
        assertFalse(full(heights).passed());
        assertFalse(full(chest).result(Category.BLOCK_ENTITIES).passed());
        assertFalse(full(chest).passed());
    }

    @Test
    void biomeChangeFailsEvenWithinBlockNoise() throws IOException {
        Path candidate = world("c", chunks -> chunks.get(0).block(4095, "minecraft:dirt").biome(0, "minecraft:desert"));

        Verdict verdict = full(candidate);

        assertFalse(verdict.passed(), verdict.report());
        assertTrue(verdict.result(Category.BLOCKS).passed());
        assertFalse(verdict.result(Category.BIOMES).passed());
        assertEquals(1, verdict.result(Category.BIOMES).elements());
    }

    @Test
    void structureChangesFail() throws IOException {
        Path start = world("s", chunks -> chunks.get(0).starts.put("minecraft:mansion",
                TestChunk.start("minecraft:mansion", -1, 0)));
        Path reference = world("f", chunks -> chunks.get(0).references.put("minecraft:village", new long[]{7}));

        assertFalse(full(start).passed());
        assertFalse(full(start).result(Category.STRUCTURE_STARTS).passed());
        assertFalse(full(reference).passed());
        assertFalse(full(reference).result(Category.REFERENCES).passed());
    }

    @Test
    void strictDifferenceBetweenReferencesIsSaid() throws IOException {
        references = List.of(references.get(0), references.get(1),
                world("r4", chunks -> chunks.get(0).biome(0, "minecraft:desert")));

        Verdict verdict = full(world("c", chunks -> {
        }));

        assertFalse(verdict.passed());
        assertTrue(verdict.result(Category.BIOMES).referencesDiffer());
        assertFalse(verdict.result(Category.REFERENCES).referencesDiffer());
    }

    @Test
    void missingChunkFailsVerdict() throws IOException {
        TestWorld partial = new TestWorld(dir.resolve("partiel")).put(new TestChunk(0, 0));
        TestWorld carversPartial = new TestWorld(dir.resolve("partielCarvers"))
                .put(new TestChunk(0, 0).status("minecraft:carvers"));

        Verdict verdict = full(partial.root);

        assertFalse(verdict.passed(), verdict.report());
        assertEquals(1, verdict.problems().size(), verdict.problems().toString());
        assertTrue(verdict.problems().get(0).contains("(-1,0)"));
        assertFalse(carvers(carversWorld("ref", c -> {
        }), carversPartial.root).passed());
        // Absent d'une référence : l'échec vaut aussi.
        assertFalse(carvers(carversPartial.root, carversWorld("cand", c -> {
        })).passed());
    }

    @Test
    void chunkNotAtSnapshotStatusFails() throws IOException {
        Path lit = world("light", chunks -> chunks.get(0).status("minecraft:light"));

        Verdict verdict = full(lit);

        assertFalse(verdict.passed(), verdict.report());
        assertTrue(verdict.problems().get(0).contains("minecraft:light"), verdict.problems().toString());

        // Des chunks terminés ne valent pas un instantané CARVERS, même identiques.
        Path finished = world("finis", chunks -> {
        });
        assertFalse(carvers(finished, references.get(0)).passed());
    }

    @Test
    void carversBlocksMustMatchEveryReference() throws IOException {
        Path first = carversWorld("k1", chunks -> {
        });
        Path second = carversWorld("k2", chunks -> chunks.get(0).block(0, "minecraft:dirt"));
        Path same = carversWorld("k3", chunks -> {
        });

        assertTrue(carvers(first, same).passed(), carvers(first, same).report());
        Verdict verdict = Verdict.judge(Snapshot.CARVERS, List.of(first, second), same, OVERWORLD, TestWorld.AREA);
        assertFalse(verdict.passed());
        assertEquals(1, verdict.result(Category.BLOCKS).elements());
    }

    /** Le relief doit être strictement identique : une carte de hauteur différente avant décorations fait échouer. */
    @Test
    void carversHeightmapsMustMatch() throws IOException {
        Path reference = carversWorld("h1", chunks -> {
        });
        Path candidate = carversWorld("h2", chunks -> chunks.get(0).heightmaps.get("WORLD_SURFACE")[0] = 90);

        Verdict verdict = carvers(reference, candidate);
        assertFalse(verdict.passed(), verdict.report());
        assertEquals(1, verdict.result(Category.HEIGHTMAPS).elements());
    }

    @Test
    void entitiesAndLightDoNotAffectVerdict() throws IOException {
        byte[] lit = new byte[2048];
        Arrays.fill(lit, (byte) 0xFF);
        TestWorld candidate = TestWorld.standard(dir.resolve("c"), chunks -> chunks.get(0).blockLight.put(0, lit))
                .putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 1, 70, 1, 1)));

        Verdict verdict = full(candidate.root);

        assertTrue(verdict.passed(), verdict.report());
        assertEquals(1, verdict.result(Category.ENTITIES).elements());
        assertEquals(4096, verdict.result(Category.LIGHT).elements());
        assertTrue(verdict.report().contains("entités"), verdict.report());
    }

    @Test
    void chunksOutsideAreaAreIgnored() throws IOException {
        TestWorld candidate = TestWorld.standard(dir.resolve("c"));
        candidate.put(new TestChunk(1, 0).status("minecraft:noise"));

        assertTrue(full(candidate.root).passed());
    }

    @Test
    void fullNeedsThreeReferences() {
        assertThrows(IllegalArgumentException.class, () -> Verdict.judge(Snapshot.FULL, references.subList(0, 2),
                references.get(2), OVERWORLD, TestWorld.AREA));
        assertThrows(IllegalArgumentException.class, () -> Verdict.judge(Snapshot.CARVERS, List.of(),
                references.get(0), OVERWORLD, TestWorld.AREA));
    }

    @Test
    void sameWorldTwiceIsRefused() {
        // Un candidat comparé à lui-même passerait toujours.
        assertThrows(IllegalArgumentException.class, () -> full(references.get(1)));
        assertThrows(IllegalArgumentException.class, () -> Verdict.judge(Snapshot.FULL,
                List.of(references.get(0), references.get(1), references.get(1)), references.get(2),
                OVERWORLD, TestWorld.AREA));
        assertThrows(IllegalArgumentException.class, () -> full(dir.resolve("nulle-part")));
    }
}
