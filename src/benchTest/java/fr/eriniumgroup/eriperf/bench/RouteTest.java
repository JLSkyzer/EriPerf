package fr.eriniumgroup.eriperf.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class RouteTest {
    private static final List<Route.Leg> LEGS = List.of(
            new Route.Leg("repos", 3, 0, 0), new Route.Leg("vol", 2, 1.6, 0), new Route.Leg("arrivee", 5, 0, 4000));

    @Test
    void eachLegLastsItsTicksThenTheNextOneStarts() {
        Route route = new Route(LEGS);
        assertEquals("repos", route.leg().name());
        assertTrue(route.starting());
        assertFalse(route.tick());
        assertFalse(route.starting());
        assertFalse(route.tick());
        assertTrue(route.tick());
        assertEquals("vol", route.leg().name());
        assertTrue(route.starting());
        assertFalse(route.tick());
        assertTrue(route.tick());
        assertEquals("arrivee", route.leg().name());
        assertFalse(route.done());
    }

    @Test
    void aLegCanEndBeforeItsTicksWhenTheViewIsComplete() {
        Route route = new Route(List.of(LEGS.get(2)));
        route.tick();
        route.endLeg();
        assertTrue(route.done());
    }

    @Test
    void theViewCountsOnlyTheColumnsTheGameSends() {
        // Un losange autour du joueur tient lieu de la forme du jeu : 13 colonnes, dont 4 à l'est.
        Route.Presence sent = (x, z) -> Math.abs(x - 10) + Math.abs(z + 4) <= 2;
        assertEquals(new Route.View(0, 13), Route.view(10, -4, 2, sent, (x, z) -> true));
        assertEquals(new Route.View(13, 13), Route.view(10, -4, 2, sent, (x, z) -> false));
        assertEquals(new Route.View(4, 13), Route.view(10, -4, 2, sent, (x, z) -> x <= 10));
    }
}
