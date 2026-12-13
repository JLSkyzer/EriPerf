package fr.eriniumgroup.eriperf.compare;

import fr.eriniumgroup.eriperf.compare.WorldDiff.Category;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Juge un monde candidat contre des mondes de référence produits par le jeu de base avec la même graine.
 * <p>
 * Règle stricte : les blocs, biomes et cartes de hauteur du candidat doivent, position par position, être ceux d'une
 * des références (le jeu seul tranche parfois autrement entre deux biomes à égalité) ; le reste doit être égal à
 * chaque référence.
 * <p>
 * Instantané {@code CARVERS} (avant les décorations) : tout est strict, sauf entités et lumière, rapportées.
 * <p>
 * Instantané {@code FULL} : biomes, structures et données diverses stricts ; pour les blocs, les cartes de hauteur,
 * les blocs-entités, les post-traitements et les ticks, le candidat ne doit pas s'écarter de la référence la plus
 * proche plus que les références ne s'écartent entre elles, catégorie par catégorie, sur toute la zone ; et le
 * {@linkplain Census recensement} des états de blocs doit rester dans la marge des références.
 * <p>
 * Instantané {@code EXACT} : un monde enregistré puis relu et réécrit. Tout est strict, lumière, entités entières et
 * délais des ticks compris, contre chaque référence, position par position.
 */
public final class Verdict {
    /** Nombre de problèmes détaillés dans le compte rendu. */
    private static final int PROBLEMS_SHOWN = 10;

    public enum Snapshot {
        FULL("minecraft:full", 3),
        CARVERS("minecraft:carvers", 1),
        EXACT("minecraft:full", 1);

        final String status;
        final int minimumReferences;

        Snapshot(String status, int minimumReferences) {
            this.status = status;
            this.minimumReferences = minimumReferences;
        }
    }

    public enum Rule {
        /** Aucune valeur que le jeu n'ait pas produite dans les références. */
        STRICT,
        /** Écart à la référence la plus proche borné par le plus grand écart entre références. */
        WITHIN_NOISE,
        /** Nombre de blocs de chaque état dans la marge des références. */
        CENSUS,
        /** Rapporté, sans effet sur le verdict. */
        REPORT_ONLY
    }

    /**
     * @param chunks            chunks qui diffèrent (toutes références confondues en règle stricte, sinon contre la
     *                          plus proche)
     * @param elements          éléments qui diffèrent (le plus grand écart en règle stricte, sinon le plus petit)
     * @param tolerated         plus grand écart entre deux références ; 0 en règle stricte
     * @param referencesDiffer  les références elles-mêmes ne sont pas d'accord
     */
    public record Result(Rule rule, int chunks, long elements, long tolerated, boolean passed, List<String> examples,
                         boolean referencesDiffer) {
    }

    private final String header;
    private final Map<Category, Result> results;
    private final List<String> problems;

    private Verdict(String header, Map<Category, Result> results, List<String> problems) {
        this.header = header;
        this.results = results;
        this.problems = problems;
    }

    /** La règle d'une catégorie, ou {@code null} si elle ne s'applique pas à cet instantané. */
    static Rule rule(Snapshot snapshot, Category category) {
        if (category == Category.CENSUS) {
            return snapshot == Snapshot.FULL ? Rule.CENSUS : null;
        }
        if (snapshot == Snapshot.EXACT) {
            return Rule.STRICT;
        }
        return switch (category) {
            case BIOMES, STRUCTURE_STARTS, REFERENCES, OTHER -> Rule.STRICT;
            case BLOCKS, BLOCK_ENTITIES, HEIGHTMAPS, POST_PROCESSING, CARVING_MASKS, TICKS ->
                    snapshot == Snapshot.CARVERS ? Rule.STRICT : Rule.WITHIN_NOISE;
            case ENTITIES, LIGHT -> Rule.REPORT_ONLY;
            case CENSUS -> throw new IllegalStateException();
        };
    }

    /**
     * @throws IllegalArgumentException mauvaise utilisation : pas assez de références, monde introuvable ou donné
     *                                  deux fois, dimension inconnue
     */
    public static Verdict judge(Snapshot snapshot, List<Path> references, Path candidate, ResourceLocation dimension,
                                Area area) throws IOException {
        return judge(snapshot, references, List.of(), candidate, dimension, area);
    }

    /**
     * @param biomeReferences autres mondes du jeu seul, à n'importe quel état, dont seuls les biomes comptent
     */
    public static Verdict judge(Snapshot snapshot, List<Path> references, List<Path> biomeReferences, Path candidate,
                                ResourceLocation dimension, Area area) throws IOException {
        if (references.size() < snapshot.minimumReferences) {
            throw new IllegalArgumentException("l'instantané " + snapshot + " demande au moins "
                    + snapshot.minimumReferences + " référence(s), " + references.size() + " donnée(s)");
        }
        boolean exact = snapshot == Snapshot.EXACT;
        // Un monde relu doit garder ses propres biomes, pas ceux qu'un autre lancement aurait pu choisir.
        if (exact && !biomeReferences.isEmpty()) {
            throw new IllegalArgumentException("l'instantané EXACT ne prend pas de référence de biomes");
        }
        List<Path> worlds = new ArrayList<>();
        worlds.add(candidate);
        worlds.addAll(references);
        worlds.addAll(biomeReferences);
        List<ChunkData.Source> sources = new ArrayList<>();
        for (Path world : worlds) {
            sources.add(new ChunkData.Source(world, dimension));
        }
        // Un candidat comparé à lui-même passerait toujours ; une référence répétée ne mesure aucun bruit.
        for (int i = 0; i < worlds.size(); i++) {
            for (int j = i + 1; j < worlds.size(); j++) {
                if (Files.isSameFile(worlds.get(i), worlds.get(j))) {
                    throw new IllegalArgumentException("le même monde est donné deux fois : " + worlds.get(i));
                }
            }
        }

        List<WorldDiff> againstReferences = new ArrayList<>();
        List<WorldDiff> betweenReferences = new ArrayList<>();
        boolean decorated = snapshot == Snapshot.FULL;
        for (int i = 0; i < references.size(); i++) {
            againstReferences.add(new WorldDiff(decorated, exact));
            for (int j = i + 1; j < references.size(); j++) {
                betweenReferences.add(new WorldDiff(decorated, exact));
            }
        }
        List<Census> censuses = new ArrayList<>();
        for (int i = 0; i <= references.size(); i++) {
            censuses.add(new Census());
        }

        WorldDiff unseen = new WorldDiff();
        List<String> problems = new ArrayList<>();
        for (int z = area.z0(); z <= area.z1(); z++) {
            for (int x = area.x0(); x <= area.x1(); x++) {
                String chunk = WorldDiff.label(x, z);
                int before = problems.size();
                List<ChunkData> loaded = new ArrayList<>();
                List<ChunkData> biomesOnly = new ArrayList<>();
                for (int i = 0; i < sources.size(); i++) {
                    boolean extra = i > references.size();
                    String world = i == 0 ? "candidat" : extra ? "monde de biomes " + (i - references.size())
                            : "monde de référence " + i;
                    ChunkData data = WorldDiff.load(sources.get(i), x, z, world, problems);
                    if (extra) {
                        if (data != null) {
                            biomesOnly.add(data);
                        }
                        continue;
                    }
                    if (data != null && !data.status.equals(snapshot.status)) {
                        problems.add("chunk " + chunk + " à l'état " + data.status + " au lieu de " + snapshot.status
                                + " dans le " + world);
                    }
                    loaded.add(data);
                }
                // Un chunk en défaut fait déjà échouer : le compter fausserait le bruit entre références.
                if (problems.size() != before) {
                    continue;
                }
                unseen.addUnseen(chunk, loaded.get(0), loaded.subList(1, loaded.size()), biomesOnly);
                for (int i = 0; decorated && i < loaded.size(); i++) {
                    censuses.get(i).add(loaded.get(i));
                }
                int pair = 0;
                for (int i = 1; i < loaded.size(); i++) {
                    againstReferences.get(i - 1).add(chunk, loaded.get(0), loaded.get(i));
                    for (int j = i + 1; j < loaded.size(); j++) {
                        betweenReferences.get(pair++).add(chunk, loaded.get(i), loaded.get(j));
                    }
                }
            }
        }

        Map<Category, Result> results = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            Rule rule = rule(snapshot, category);
            if (rule == null) {
                continue;
            }
            if (rule == Rule.CENSUS) {
                List<String> outside = Census.outside(censuses.get(0), censuses.subList(1, censuses.size()));
                results.put(category, new Result(rule, 0, outside.size(), 0, outside.isEmpty(),
                        outside.stream().limit(WorldDiff.EXAMPLES).toList(), false));
                continue;
            }
            boolean perPosition = !exact && (category == Category.BLOCKS || category == Category.BIOMES
                    || category == Category.HEIGHTMAPS);
            results.put(category, result(rule, category,
                    rule == Rule.STRICT && perPosition ? List.of(unseen) : againstReferences, betweenReferences));
        }
        String header = "Instantané " + snapshot + ", " + dimension + ", chunks x " + area.x0() + ".." + area.x1()
                + ", z " + area.z0() + ".." + area.z1() + ", " + references.size() + " référence(s)";
        return new Verdict(header, results, Collections.unmodifiableList(problems));
    }

    private static Result result(Rule rule, Category category, List<WorldDiff> againstReferences,
                                 List<WorldDiff> betweenReferences) {
        long noise = betweenReferences.stream().mapToLong(diff -> diff.elements(category)).max().orElse(0);
        if (rule == Rule.STRICT) {
            Set<String> chunks = new LinkedHashSet<>();
            long elements = 0;
            for (WorldDiff diff : againstReferences) {
                chunks.addAll(diff.chunkLabels(category));
                elements = Math.max(elements, diff.elements(category));
            }
            return new Result(rule, chunks.size(), elements, 0, elements == 0,
                    chunks.stream().limit(WorldDiff.EXAMPLES).toList(), noise > 0);
        }
        WorldDiff closest = againstReferences.stream()
                .min(Comparator.comparingLong(diff -> diff.elements(category)))
                .orElseThrow();
        long elements = closest.elements(category);
        return new Result(rule, closest.chunks(category), elements, noise,
                rule == Rule.REPORT_ONLY || elements <= noise, closest.examples(category), noise > 0);
    }

    public boolean passed() {
        return problems.isEmpty() && results.values().stream().allMatch(Result::passed);
    }

    public Result result(Category category) {
        return results.get(category);
    }

    /** Chunks absents, illisibles ou pas à l'état de l'instantané : chacun suffit à faire échouer. */
    public List<String> problems() {
        return problems;
    }

    public String report() {
        StringBuilder text = new StringBuilder(header).append('\n');
        for (Category category : results.keySet()) {
            Result result = results.get(category);
            if (result.rule() == Rule.CENSUS) {
                text.append("  ").append(category.label).append(" : ").append(result.elements()).append(' ')
                        .append(category.unit).append(" : ").append(result.passed() ? "OK" : "ÉCHEC").append('\n');
                result.examples().forEach(example -> text.append("    ").append(example).append('\n'));
                continue;
            }
            text.append("  ").append(category.label).append(" : ")
                    .append(result.chunks()).append(" chunk(s), ")
                    .append(result.elements()).append(' ').append(category.unit).append(" ; ");
            switch (result.rule()) {
                case CENSUS -> throw new IllegalStateException();
                case STRICT -> text.append("strict : ").append(result.passed() ? "OK" : "ÉCHEC");
                case WITHIN_NOISE -> text.append("toléré ").append(result.tolerated())
                        .append(" (bruit entre références) : ").append(result.passed() ? "OK" : "ÉCHEC");
                case REPORT_ONLY -> text.append("pour information (entre références : ")
                        .append(result.tolerated()).append(')');
            }
            if (result.rule() == Rule.STRICT && result.referencesDiffer()) {
                text.append(" ; les références diffèrent déjà entre elles");
            }
            if (!result.examples().isEmpty()) {
                text.append(" ; ex. ").append(String.join(" ", result.examples()));
            }
            text.append('\n');
        }
        if (!problems.isEmpty()) {
            text.append("Problèmes (").append(problems.size()).append(") :\n");
            problems.stream().limit(PROBLEMS_SHOWN).forEach(problem -> text.append("  ").append(problem).append('\n'));
            if (problems.size() > PROBLEMS_SHOWN) {
                text.append("  ... et ").append(problems.size() - PROBLEMS_SHOWN).append(" autre(s)\n");
            }
        }
        return text.append("Verdict : ").append(passed() ? "CONFORME" : "ÉCHEC").append('\n').toString();
    }
}
