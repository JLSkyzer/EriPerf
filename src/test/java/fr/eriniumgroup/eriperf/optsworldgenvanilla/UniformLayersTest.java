package fr.eriniumgroup.eriperf.optsworldgenvanilla;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class UniformLayersTest {
    /** Layers 10 to 14, four cells each, all at level 63 unless set otherwise. */
    private final Map<String, Integer> levels = new HashMap<>();
    private int asked;
    private final UniformLayers layers = new UniformLayers(10, 5, 4, (cell, gridY) -> {
        this.asked++;
        return this.levels.getOrDefault(gridY + "/" + cell, 63);
    });

    @Test
    void aBlockAtOrAboveTheOneLevelAroundItIsEmpty() {
        assertTrue(this.layers.emptyAround(12, 63));
        assertTrue(this.layers.emptyAround(12, 200));
    }

    @Test
    void aBlockBelowThatLevelIsNot() {
        assertFalse(this.layers.emptyAround(12, 62));
    }

    @Test
    void oneCellAtAnotherLevelIsEnough() {
        this.levels.put("13/3", 40);

        assertFalse(this.layers.emptyAround(12, 200));
        assertTrue(this.layers.emptyAround(11, 200));
    }

    @Test
    void layersAtDifferentLevelsAreNotEmptyEvenIfBothAreBelowTheBlock() {
        for (int cell = 0; cell < 4; cell++) {
            this.levels.put("13/" + cell, 40);
        }

        assertFalse(this.layers.emptyAround(12, 200));
    }

    @Test
    void everyCellIsAskedAboutOnce() {
        this.layers.emptyAround(12, 200);
        this.layers.emptyAround(12, 201);
        this.layers.emptyAround(11, 201);

        assertEquals(16, this.asked); // layers 10 to 13, four cells each
    }

    @Test
    void nothingIsKnownOutsideTheLayers() {
        assertFalse(this.layers.emptyAround(10, 200));
        assertFalse(this.layers.emptyAround(14, 200));
        assertFalse(this.layers.emptyAround(-50, 200));
    }
}
