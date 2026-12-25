package fr.eriniumgroup.eriperf.base;

import java.util.Locale;

/**
 * The paces offered to the player for {@link LoadingPace}. The values were measured with a moving player; any other
 * number can be set by hand.
 */
public enum LoadingPreset {
    FAST(0),
    THROTTLED(150),
    VERY_THROTTLED(60);

    private final int chunksPerSecond;

    LoadingPreset(int chunksPerSecond) {
        this.chunksPerSecond = chunksPerSecond;
    }

    public int chunksPerSecond() {
        return this.chunksPerSecond;
    }

    /** The word of the command, such as {@code very-throttled}. */
    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** The preset of this pace, or {@code null} for a number set by hand. */
    public static LoadingPreset of(int chunksPerSecond) {
        for (LoadingPreset preset : values()) {
            if (preset.chunksPerSecond == chunksPerSecond) {
                return preset;
            }
        }
        return null;
    }
}
