package fr.eriniumgroup.eriperf.bench;

import java.util.List;

/** Trajet du joueur en mode {@code walk} : des étapes comptées en ticks du client. */
public final class Route {
    /**
     * @param speed blocs par tick vers l'est
     * @param jump blocs sautés vers le sud au début de l'étape ; 0 : aucun saut
     */
    public record Leg(String name, int ticks, double speed, int jump) {}

    /** La colonne {@code x}, {@code z} est-elle chez le client ? */
    public interface Presence {
        boolean has(int x, int z);
    }

    /** Colonnes attendues autour du joueur, et celles qui manquent. */
    public record View(int missing, int expected) {}

    private final List<Leg> legs;
    private int index;
    private int ticks;

    public Route(List<Leg> legs) {
        this.legs = legs;
    }

    public boolean done() {
        return index >= legs.size();
    }

    /** L'étape en cours ; aucune quand le trajet est {@link #done() fini}. */
    public Leg leg() {
        return legs.get(index);
    }

    /** Vrai tant que l'étape en cours n'a fait aucun tick. */
    public boolean starting() {
        return ticks == 0;
    }

    /** Avance d'un tick ; rend vrai quand il finit l'étape. */
    public boolean tick() {
        if (++ticks < leg().ticks()) {
            return false;
        }
        endLeg();
        return true;
    }

    /** Finit l'étape en cours avant son dernier tick. */
    public void endLeg() {
        index++;
        ticks = 0;
    }

    /**
     * Regarde les colonnes à moins de {@code radius + 1} du joueur : celles que le jeu lui envoie
     * ({@code sent}), et parmi elles celles que le client n'a pas.
     */
    public static View view(int centerX, int centerZ, int radius, Presence sent, Presence present) {
        int missing = 0;
        int expected = 0;
        for (int x = centerX - radius - 1; x <= centerX + radius + 1; x++) {
            for (int z = centerZ - radius - 1; z <= centerZ + radius + 1; z++) {
                if (sent.has(x, z)) {
                    expected++;
                    if (!present.has(x, z)) {
                        missing++;
                    }
                }
            }
        }
        return new View(missing, expected);
    }
}
