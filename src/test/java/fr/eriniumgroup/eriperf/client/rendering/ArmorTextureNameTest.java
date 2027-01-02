package fr.eriniumgroup.eriperf.client.rendering;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class ArmorTextureNameTest {
    private static final String TEXTURE = "%s:textures/models/armor/%s_layer_%d%s.png";

    @Test
    void writesTheNameStringFormatWrites() {
        for (Object[] values : new Object[][]{
                {"minecraft", "iron", 1, ""}, {"minecraft", "leather", 2, "_overlay"}, {"some_mod", "a/b%s", 1, "_%d"}}) {
            assertEquals(String.format(Locale.ROOT, TEXTURE, values), ArmorTextureName.format(TEXTURE, values));
        }
        assertEquals("_overlay", ArmorTextureName.format("_%s", new Object[]{"overlay"}));
    }

    @Test
    void leavesAnyOtherPatternToTheGame() {
        assertNull(ArmorTextureName.format("%s:textures/%s.png", new Object[]{"minecraft", "iron"}));
        assertNull(ArmorTextureName.format(TEXTURE, new Object[]{"minecraft", "iron", 1}));
        assertNull(ArmorTextureName.format("_%s", new Object[]{"a", "b"}));
    }
}
