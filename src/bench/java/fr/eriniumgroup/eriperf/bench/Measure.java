package fr.eriniumgroup.eriperf.bench;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Comptes d'une passe sur son rectangle : chunks neufs, sauvegardes, réécritures, motifs de rejet.
 * Les étapes de génération sont données par leur rang, ce qui permet de tester sans le jeu.
 */
public final class Measure {
    /**
     * Écart toléré entre la charge de la machine et celle du jeu, en part de tous les cœurs. Mesuré du 13 au 15/12 :
     * sans perturbation, 2 à 3 % sur serveur dédié et 6 à 7 % en solo ; les séries lentes en avaient davantage (en
     * solo, 11 % pour 8 % de débit en moins).
     */
    private static final double FOREIGN_LIMIT_SERVER = 0.06;
    private static final double FOREIGN_LIMIT_SOLO = 0.085;

    /** Motif de rejet d'une passe perturbée par autre chose que le jeu, ou {@code null}. */
    public static String foreignLoad(double systemLoad, double jvmLoad, boolean solo) {
        double foreign = systemLoad - jvmLoad;
        if (systemLoad < 0 || jvmLoad < 0 || foreign <= (solo ? FOREIGN_LIMIT_SOLO : FOREIGN_LIMIT_SERVER)) {
            return null;
        }
        return "charge extérieure au jeu : " + Math.round(foreign * 100) + " % de la machine";
    }

    private final Order.Rect rect;
    private final boolean generation;
    private final boolean measured;
    private final int target;
    /** Position vers dernière étape vue sur disque ; partagé entre les passes d'un même lancement. */
    private final Map<Long, Integer> disk;

    private final Set<Long> completed = new HashSet<>();
    private final Set<Long> rewritten = new HashSet<>();
    private final Set<Long> beyond = new HashSet<>();
    private final long[] doneAt;
    private int newChunks;
    private int saves;

    Measure(Order.Rect rect, boolean generation, boolean measured, int target, Map<Long, Integer> disk) {
        this.rect = rect;
        this.generation = generation;
        this.measured = measured;
        this.target = target;
        this.disk = disk;
        this.doneAt = new long[rect.count()];
    }

    private boolean outside(long key) {
        return !rect.contains(Order.x(key), Order.z(key));
    }

    private void seenOnDisk(long key, int status) {
        disk.put(key, status);
        if (status > target) {
            beyond.add(key);
        }
    }

    void loadedFromDisk(long key, int status) {
        if (!outside(key)) {
            seenOnDisk(key, status);
        }
    }

    /** Compte la sauvegarde d'un chunk de la passe. Faux pour un chunk hors du rectangle. */
    boolean saved(long key, int status) {
        if (outside(key)) {
            return false;
        }
        saves++;
        if (disk.containsKey(key)) {
            rewritten.add(key);
        }
        seenOnDisk(key, status);
        return true;
    }

    /** Le chunk a atteint l'étape demandée. Faux s'il est hors passe ou déjà compté. */
    boolean completed(long key, long nanos) {
        if (outside(key) || !completed.add(key)) {
            return false;
        }
        Integer before = disk.get(key);
        if (before == null || before < target) {
            newChunks++;
        }
        doneAt[completed.size() - 1] = nanos;
        return true;
    }

    int done() {
        return completed.size();
    }

    /** Heure de fin du n-ième chunk terminé, n à partir de zéro. */
    long doneAt(int index) {
        return doneAt[index];
    }

    int newChunks() {
        return newChunks;
    }

    int saves() {
        return saves;
    }

    int rewrittenChunks() {
        return rewritten.size();
    }

    int beyondTarget() {
        return beyond.size();
    }

    /** Chunks du rectangle présents sur disque à l'étape demandée ou après. */
    int written() {
        int written = 0;
        for (long key : Order.positions(rect, null)) {
            Integer status = disk.get(key);
            if (status != null && status >= target) {
                written++;
            }
        }
        return written;
    }

    /** Vide si la passe est acceptée ; une passe de chauffe l'est toujours. */
    List<String> rejections(String state, boolean drained) {
        List<String> reasons = new ArrayList<>();
        if (!measured) {
            return reasons;
        }
        int total = rect.count();
        if (!state.equals("complet")) {
            reasons.add("passe " + state);
        }
        if (generation && newChunks < total) {
            reasons.add("chunks neufs : " + newChunks + " sur " + total);
        }
        if (!generation && newChunks > 0) {
            reasons.add("chunks générés pendant un rechargement : " + newChunks);
        }
        if (written() < total) {
            reasons.add("chunks écrits sur disque : " + written() + " sur " + total);
        }
        if (!beyond.isEmpty()) {
            reasons.add("chunks menés au-delà de l'instantané : " + beyond.size());
        }
        if (!drained) {
            reasons.add("déchargement incomplet");
        }
        return reasons;
    }
}
