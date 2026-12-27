package fr.eriniumgroup.eriperf;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class MixinConfigTest {
    /**
     * Another mod's access transformer can make public a method we overwrite (TerraBlender does it to
     * {@code SurfaceRules.Context}). Mixin then refuses a protected or private overwrite, unless the
     * config tells it to give the overwrite the visibility of its target.
     */
    @Test
    void overwritesTakeTheVisibilityOfTheirTarget() throws IOException {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream("eriperf.mixins.json");
             Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject config = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject overwrites = config.getAsJsonObject("overwrites");
            assertTrue(overwrites != null && overwrites.get("conformVisibility").getAsBoolean());
        }
    }
}
