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

    /** Ce que le jeu enregistre à côté des blocs et qu'un module d'écriture ou de fluides peut perdre. */
    @Test
    void lostChunkDataFailsBeforeDecoration() throws IOException {
        references = List.of(carversWorld("ref", chunks -> {
            chunks.get(0).postProcessing.put(3, List.of((short) 17, (short) 18));
            chunks.get(0).blockTicks.add(TestChunk.tick("minecraft:sand", -16, 4, 0, 1));
            chunks.get(0).fluidTicks.add(TestChunk.tick("minecraft:water", -16, 5, 0, 1));
        }));
        Consumer<List<TestChunk>> same = chunks -> {
            chunks.get(0).postProcessing.put(3, List.of((short) 18, (short) 17));
            chunks.get(0).blockTicks.add(TestChunk.tick("minecraft:sand", -16, 4, 0, -7));
            chunks.get(0).fluidTicks.add(TestChunk.tick("minecraft:water", -16, 5, 0, 1));
        };

        Verdict kept = against(Snapshot.CARVERS, carversWorld("kept", same));
        Verdict marks = against(Snapshot.CARVERS,
                carversWorld("marks", same.andThen(c -> c.get(0).postProcessing.clear())));
        Verdict masks = against(Snapshot.CARVERS,
                carversWorld("masks", same.andThen(c -> c.get(0).carvingMask = new long[]{4})));
        Verdict blockTicks = against(Snapshot.CARVERS,
                carversWorld("ticks", same.andThen(c -> c.get(0).blockTicks.clear())));
        Verdict fluidTicks = against(Snapshot.CARVERS,
                carversWorld("fluids", same.andThen(c -> c.get(0).fluidTicks.clear())));

        // L'ordre des positions et le délai restant dépendent du temps et de l'ordre d'arrivée.
        assertTrue(kept.passed(), kept.report());
        assertFalse(marks.result(Category.POST_PROCESSING).passed(), marks.report());
        assertEquals(2, marks.result(Category.POST_PROCESSING).elements());
        assertFalse(masks.result(Category.CARVING_MASKS).passed(), masks.report());
        assertFalse(blockTicks.result(Category.TICKS).passed(), blockTicks.report());
        assertFalse(fluidTicks.result(Category.TICKS).passed(), fluidTicks.report());
    }

    @Test
    void unknownOrOtherChunkKeysMustMatch() throws IOException {
        references = List.of(carversWorld("ref", chunks -> chunks.get(0).extra.putString("ForgeCaps", "a")));

        Verdict same = against(Snapshot.CARVERS,
                carversWorld("same", chunks -> chunks.get(0).extra.putString("ForgeCaps", "a")));
        Verdict lost = against(Snapshot.CARVERS, carversWorld("lost", chunks -> {
        }));
        Verdict version = against(Snapshot.CARVERS, carversWorld("version", chunks -> {
            chunks.get(0).extra.putString("ForgeCaps", "a");
            chunks.get(0).extra.putInt("DataVersion", 1);
        }));

        assertTrue(same.passed(), same.report());
        assertFalse(lost.result(Category.OTHER).passed(), lost.report());
        assertFalse(version.result(Category.OTHER).passed(), version.report());
    }

    @Test
    void ticksHaveTheirOwnNoiseOnAFinishedWorld() throws IOException {
        Path one = world("t1", chunks -> chunks.get(0).fluidTicks.add(TestChunk.tick("minecraft:water", -16, 5, 0, 1)));

        Verdict verdict = full(one);

        assertFalse(verdict.result(Category.TICKS).passed(), verdict.report());
    }

    /**
     * Un total de positions différentes ne distingue pas le bruit d'un défaut systématique : le recensement compare
     * le nombre de blocs de chaque état.
     */
    @Test
    void systematicReplacementFailsTheCensusWithinPositionalNoise() throws IOException {
        references = List.of(
                world("n1", chunks -> {
                }),
                world("n2", chunks -> fill(chunks.get(0), 3000, 1000, "minecraft:dirt")),
                world("n3", chunks -> fill(chunks.get(0), 2000, 1000, "minecraft:dirt")));

        Verdict verdict = full(world("swap", chunks -> fill(chunks.get(0), 0, 500, "minecraft:gravel")));

        assertTrue(verdict.result(Category.BLOCKS).passed(), verdict.report());
        assertFalse(verdict.result(Category.CENSUS).passed(), verdict.report());
        assertFalse(verdict.passed());
        assertTrue(verdict.report().contains("minecraft:gravel"), verdict.report());
    }

    @Test
    void censusSeesBlockEntitiesThatLostTheirContent() throws IOException {
        Consumer<List<TestChunk>> chests = chunks -> {
            for (int i = 0; i < 20; i++) {
                chunks.get(0).blockEntities.add(TestChunk.blockEntity(-16 + i % 16, 4 + i / 16, 0, "a"));
            }
        };
        references = List.of(world("b1", chests),
                world("b2", chests.andThen(c -> c.get(0).blockEntities.subList(0, 20).clear())),
                world("b3", chests));
        Path candidate = world("emptied", chests.andThen(
                c -> c.get(0).blockEntities.forEach(chest -> chest.remove("LootTable"))));

        Verdict verdict = full(candidate);

        assertTrue(verdict.result(Category.BLOCK_ENTITIES).passed(), verdict.report());
        assertFalse(verdict.result(Category.CENSUS).passed(), verdict.report());
    }

    @Test
    void exactComparisonAcceptsNoDifferenceAtAll() throws IOException {
        byte[] lit = new byte[2048];
        Arrays.fill(lit, (byte) 0xFF);
        Consumer<List<TestChunk>> base = chunks -> chunks.get(0).fluidTicks.add(
                TestChunk.tick("minecraft:water", -16, 5, 0, 5));
        references = List.of(world("ref", base));
        TestWorld entities = TestWorld.standard(dir.resolve("e1"), base);
        entities.putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 1, 70, 1, 1)));
        TestWorld other = TestWorld.standard(dir.resolve("e2"), base);
        other.putEntities(0, 0, List.of(TestChunk.entity("minecraft:pig", 1, 70, 1, 2)));

        Verdict same = against(Snapshot.EXACT, world("same", base));
        Verdict light = against(Snapshot.EXACT, world("light", base.andThen(c -> c.get(0).blockLight.put(0, lit))));
        Verdict delay = against(Snapshot.EXACT, world("delay", chunks -> chunks.get(0).fluidTicks.add(
                TestChunk.tick("minecraft:water", -16, 5, 0, 6))));
        // Même type au même bloc, identifiant différent : un monde relu doit le garder.
        Verdict uuid = Verdict.judge(Snapshot.EXACT, List.of(entities.root), other.root, OVERWORLD, TestWorld.AREA);

        assertTrue(same.passed(), same.report());
        assertFalse(light.result(Category.LIGHT).passed(), light.report());
        assertFalse(delay.result(Category.TICKS).passed(), delay.report());
        assertFalse(uuid.result(Category.ENTITIES).passed(), uuid.report());
    }

    /**
     * Les biomes sont fixés avant les décorations : un monde du jeu seul arrêté avant elles dit aussi quels biomes le
     * jeu peut produire, et rien d'autre.
     */
    @Test
    void biomeReferenceWidensBiomesOnly() throws IOException {
        List<Path> extra = List.of(carversWorld("extra",
                chunks -> chunks.get(0).biome(0, "minecraft:desert").block(0, "minecraft:gravel")));

        Verdict seen = withBiomes(extra, world("c1", chunks -> chunks.get(0).biome(0, "minecraft:desert")));
        Verdict unseen = withBiomes(extra, world("c2", chunks -> chunks.get(0).biome(0, "minecraft:jungle")));
        references = List.of(carversWorld("k", chunks -> {
        }));
        Verdict blocks = Verdict.judge(Snapshot.CARVERS, references,
                extra, carversWorld("c3", chunks -> chunks.get(0).block(0, "minecraft:gravel")), OVERWORLD,
                TestWorld.AREA);

        assertTrue(seen.passed(), seen.report());
        assertFalse(unseen.result(Category.BIOMES).passed(), unseen.report());
        assertFalse(blocks.result(Category.BLOCKS).passed(), blocks.report());
    }

    @Test
    void biomeReferenceCannotBeTheCandidateNorExcuseAReloadedWorld() throws IOException {
        Path candidate = world("c", chunks -> {
        });
        Path other = carversWorld("o", chunks -> {
        });

        assertThrows(IllegalArgumentException.class, () -> withBiomes(List.of(candidate), candidate));
        assertThrows(IllegalArgumentException.class, () -> Verdict.judge(Snapshot.EXACT, references,
                List.of(other), candidate, OVERWORLD, TestWorld.AREA));
    }

    private Verdict withBiomes(List<Path> biomeReferences, Path candidate) throws IOException {
        return Verdict.judge(Snapshot.FULL, references, biomeReferences, candidate, OVERWORLD, TestWorld.AREA);
    }

    private Verdict against(Snapshot snapshot, Path candidate) throws IOException {
        return Verdict.judge(snapshot, references, candidate, OVERWORLD, TestWorld.AREA);
    }

    private static void fill(TestChunk chunk, int from, int count, String state) {
        Arrays.fill(chunk.blocks.get(0), from % 4096, from % 4096 + count, state);
    }
}
