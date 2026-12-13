package fr.eriniumgroup.eriperf.compare;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Nombre de blocs de chaque état, et de blocs-entités de chaque forme, sur toute la zone. Un défaut systématique (un
 * minerai jamais posé, des coffres vidés) change un compte, alors que le total des positions différentes reste dans
 * le bruit du jeu.
 * <p>
 * Un compte du candidat doit rester entre le plus petit et le plus grand des références, à une marge près :
 * {@code max(plancher, 3 × étendue des références, facteur × racine du compte)}. Réglage : les valeurs les plus
 * basses essayées qui n'ont donné aucun faux échec sur les mondes de deux graines et d'une zone, puis un plancher
 * relevé ; à revoir si un monde du jeu seul échoue.
 */
final class Census {
    private static final int SPREAD_FACTOR = 3;

    private final Map<String, Integer> states = new HashMap<>();
    private final Map<String, Integer> shapes = new HashMap<>();

    void add(ChunkData chunk) {
        chunk.stateCounts.forEach((state, count) -> states.merge(state, count, Integer::sum));
        chunk.blockEntityShapes.forEach((shape, count) -> shapes.merge(shape, count, Integer::sum));
    }

    /** Les comptes hors marge, les plus gros écarts d'abord. */
    static List<String> outside(Census candidate, List<Census> references) {
        List<Excess> found = new ArrayList<>();
        check(found, candidate.states, references.stream().map(census -> census.states).toList(), 128, 14);
        check(found, candidate.shapes, references.stream().map(census -> census.shapes).toList(), 8, 3);
        return found.stream()
                .sorted((a, b) -> Integer.compare(b.excess(), a.excess()))
                .map(Excess::text)
                .toList();
    }

    private record Excess(int excess, String text) {
    }

    private static void check(List<Excess> found, Map<String, Integer> candidate,
                              List<Map<String, Integer>> references, int floor, int rootFactor) {
        TreeSet<String> names = new TreeSet<>(candidate.keySet());
        references.forEach(reference -> names.addAll(reference.keySet()));
        for (String name : names) {
            int value = candidate.getOrDefault(name, 0);
            int low = Integer.MAX_VALUE;
            int high = 0;
            for (Map<String, Integer> reference : references) {
                int count = reference.getOrDefault(name, 0);
                low = Math.min(low, count);
                high = Math.max(high, count);
            }
            int excess = Math.max(value - high, low - value);
            double margin = Math.max(Math.max(floor, SPREAD_FACTOR * (high - low)),
                    rootFactor * Math.sqrt(Math.max(high, value)));
            if (excess > margin) {
                found.add(new Excess(excess, name + " : " + value + " (références " + low + " à " + high + ")"));
            }
        }
    }
}
