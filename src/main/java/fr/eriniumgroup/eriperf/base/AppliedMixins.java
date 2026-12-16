package fr.eriniumgroup.eriperf.base;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;

/**
 * Which of the enabled mixins were really applied. A mixin that is enabled but whose class never loaded is not an
 * error (The End's biome source in an Overworld-only run), but a mixin that silently never applies would make every
 * "the world is the same" check pass for the wrong reason: the report is read after each run.
 */
public final class AppliedMixins {
    private static final String PREFIX = "fr.eriniumgroup.eriperf.mixin.";
    public static final AppliedMixins INSTANCE = new AppliedMixins();

    private final Set<String> enabled = new ConcurrentSkipListSet<>();
    private final Set<String> applied = new ConcurrentSkipListSet<>();
    private final Set<String> volatileFields = new ConcurrentSkipListSet<>();

    public void enabled(String mixinClassName) {
        enabled.add(shortName(mixinClassName));
    }

    public void volatileFields(List<String> fields) {
        volatileFields.addAll(fields);
    }

    public void applied(String mixinClassName) {
        applied.add(shortName(mixinClassName));
    }

    private static String shortName(String mixinClassName) {
        return mixinClassName.startsWith(PREFIX) ? mixinClassName.substring(PREFIX.length()) : mixinClassName;
    }

    public List<String> report() {
        List<String> lines = new ArrayList<>();
        lines.add("mixins applied: " + applied.size() + " of " + enabled.size() + " enabled (" + String.join(", ", applied) + ")");
        List<String> missing = new ArrayList<>(enabled);
        missing.removeAll(applied);
        if (!missing.isEmpty()) {
            lines.add("mixins whose target was never loaded: " + String.join(", ", missing));
        }
        if (!volatileFields.isEmpty()) {
            lines.add("fields made volatile: " + volatileFields.size() + " (" + String.join(", ", volatileFields) + ")");
        }
        return lines;
    }
}
