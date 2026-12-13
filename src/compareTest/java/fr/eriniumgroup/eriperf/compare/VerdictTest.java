package fr.eriniumgroup.eriperf.compare;

import fr.eriniumgroup.eriperf.compare.Verdict.Snapshot;
import fr.eriniumgroup.eriperf.compare.WorldDiff.Category;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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

    /**
     * Relevé sur le jeu seul : d'un lancement à l'autre, le drapeau {@code hps} d'un couloir de puits de mine (spawner
     * déjà posé) diffère, car il est écrit pendant la décoration.
     */
    @Test
    void decorationStateOfAStructurePieceIsIgnoredInFull() throws IOException {
        references = List.of(mineshaft("m1", "minecraft:full", 1, 0), mineshaft("m2", "minecraft:full", 1, 0),
                mineshaft("m3", "minecraft:full", 1, 0));

        Verdict verdict = full(mineshaft("m4", "minecraft:full", 0, 0));

        assertTrue(verdict.passed(), verdict.report());
    }

    @Test
    void movedStructurePieceFailsInFull() throws IOException {
        references = List.of(mineshaft("p1", "minecraft:full", 1, 0), mineshaft("p2", "minecraft:full", 1, 0),
                mineshaft("p3", "minecraft:full", 1, 0));

        Verdict verdict = full(mineshaft("p4", "minecraft:full", 1, 16));

        assertFalse(verdict.result(Category.STRUCTURE_STARTS).passed(), verdict.report());
    }

    @Test
    void structureStartsStayStrictBeforeDecoration() throws IOException {
        Verdict verdict = carvers(mineshaft("d1", "minecraft:carvers", 0, 0), mineshaft("d2", "minecraft:carvers", 1, 0));

        assertFalse(verdict.result(Category.STRUCTURE_STARTS).passed(), verdict.report());
    }

    private Path mineshaft(String name, String status, int spiderPlaced, int x) throws IOException {
        return world(name, chunks -> {
            chunks.forEach(c -> c.status(status));
            CompoundTag piece = new CompoundTag();
            piece.putString("id", "minecraft:mscorridor");
            piece.putIntArray("BB", new int[]{x, 20, 0, x + 4, 22, 4});
            piece.putInt("hps", spiderPlaced);
            CompoundTag start = TestChunk.start("minecraft:mineshaft", -1, 0);
            ListTag children = new ListTag();
            children.add(piece);
            start.put("Children", children);
            chunks.get(0).starts.put("minecraft:mineshaft", start);
        });
    }

    @Test
    void strictDifferenceBetweenReferencesIsSaid() throws IOException {
        references = List.of(references.get(0), references.get(1),
                world("r4", chunks -> chunks.get(0).biome(0, "minecraft:desert")));

        Verdict verdict = full(world("c", chunks -> {
        }));
        Verdict unseen = full(world("u", chunks -> chunks.get(0).biome(0, "minecraft:jungle")));

        assertTrue(verdict.passed(), verdict.report());
        assertTrue(verdict.result(Category.BIOMES).referencesDiffer());
        assertFalse(verdict.result(Category.REFERENCES).referencesDiffer());
        assertFalse(unseen.result(Category.BIOMES).passed(), unseen.report());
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

    /**
     * Relevé sur le jeu seul, dans le Nether : deux lancements peuvent choisir deux biomes à égalité, et les blocs
     * suivent. Une valeur que le jeu a produite dans une des références est acceptée, toute autre échoue.
     */
    @Test
    void carversBlocksMustMatchOneReferenceAtEachPosition() throws IOException {
        references = List.of(
                carversWorld("k1", chunks -> {
                }),
                carversWorld("k2", chunks -> chunks.get(0).block(0, "minecraft:dirt")));
        Path likeSecond = carversWorld("k3", chunks -> chunks.get(0).block(0, "minecraft:dirt"));
        Path unseen = carversWorld("k4", chunks -> chunks.get(0).block(0, "minecraft:gravel"));

        Verdict accepted = Verdict.judge(Snapshot.CARVERS, references, likeSecond, OVERWORLD, TestWorld.AREA);
        Verdict refused = Verdict.judge(Snapshot.CARVERS, references, unseen, OVERWORLD, TestWorld.AREA);

        assertTrue(accepted.passed(), accepted.report());
        assertTrue(accepted.result(Category.BLOCKS).referencesDiffer());
        assertFalse(refused.passed(), refused.report());
        assertEquals(1, refused.result(Category.BLOCKS).elements());
    }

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
