package fr.eriniumgroup.eriperf.client.rendering;

import org.jetbrains.annotations.Nullable;

/** The two patterns Forge formats for each piece of armour, on each frame, joined without reading the pattern. */
public final class ArmorTextureName {
    private static final String TEXTURE = "%s:textures/models/armor/%s_layer_%d%s.png";
    private static final String SUFFIX = "_%s";

    private ArmorTextureName() {
    }

    /** What {@code String.format} gives, or null for a pattern that is not one of the two. */
    @Nullable
    public static String format(String pattern, Object[] values) {
        if (values.length == 4 && TEXTURE.equals(pattern) && values[2] instanceof Integer) {
            return values[0] + ":textures/models/armor/" + values[1] + "_layer_" + values[2] + values[3] + ".png";
        }
        if (values.length == 1 && SUFFIX.equals(pattern)) {
            return "_" + values[0];
        }
        return null;
    }
}
