package fr.eriniumgroup.eriperf.bench;

/**
 * En solo, le joueur charge sa vue après le démarrage du serveur intégré : la mesure ne commence, et le
 * nombre de chunks de base n'est relevé, qu'une fois ces chunks arrivés. Temps comptés en ticks.
 */
final class SoloStart {
    /** Durée sans nouveau chunk FULL qui vaut « la vue est chargée ». */
    private static final int QUIET_TICKS = 100;
    /** Au-delà, on commence quand même. */
    private static final int LIMIT_TICKS = 2400;

    /**
     * @param playerSince tick où le joueur a été vu pour la première fois ; -1 s'il n'est pas là
     * @param lastLoad tick du dernier chunk devenu FULL
     */
    static boolean ready(int ticks, int playerSince, int lastLoad) {
        if (playerSince < 0) {
            return false;
        }
        return ticks - Math.max(playerSince, lastLoad) >= QUIET_TICKS || ticks >= LIMIT_TICKS;
    }
}
