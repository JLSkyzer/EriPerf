package fr.eriniumgroup.eriperf.base;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** {@code debug.verifyShortcuts}: each shortcut of the mod also runs the game's way, and the differences are logged. */
public final class Shortcuts {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf shortcuts");
    /** Constant, so that the comparison costs nothing when it is off. */
    public static final boolean VERIFY = Settings.get().verifyShortcuts();
    public static final ShortcutCheck FLUIDS = new ShortcutCheck("fluids", LOGGER::info);
    public static final ShortcutCheck SUPPORTING_BLOCK = new ShortcutCheck("supporting block", LOGGER::info);
    public static final ShortcutCheck RANDOM_TICKS = new ShortcutCheck("random ticks", LOGGER::info);
    public static final ShortcutCheck AMBIENT_PARTICLES = new ShortcutCheck("ambient particles", LOGGER::info);

    private Shortcuts() {
    }
}
