package fr.eriniumgroup.eriperf.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The mod's configuration file, read before the game classes are transformed. Port of C2ME's {@code ConfigSystem}
 * (MIT, Copyright (c) 2021-2024 ishland): unset keys read {@code "default"}, each comment states the default, keys the
 * mod no longer reads are removed.
 * <p>
 * Unlike C2ME, a file that cannot be read is kept as {@code .bak} before a new one is written, and nothing here stops
 * the game: a file that cannot be moved or written is left alone, with a warning.
 */
public final class ConfigFile {
    private static final int VERSION = 1;
    private static final String DEFAULT = "default";

    private final CommentedConfig config;
    private final UnaryOperator<String> override;
    private final Map<String, String> turnedOffBy;
    private final Consumer<String> warn;
    private final Set<String> read = new HashSet<>();

    private ConfigFile(CommentedConfig config, UnaryOperator<String> override, Map<String, String> turnedOffBy,
                       Consumer<String> warn) {
        this.config = config;
        this.override = override;
        this.turnedOffBy = turnedOffBy;
        this.warn = warn;
    }

    /**
     * @param override    value that wins over the file for a key, or {@code null} (system properties)
     * @param turnedOffBy boolean keys that another installed mod asks to turn off, with that mod's id
     */
    public static ConfigFile open(Path file, UnaryOperator<String> override, Map<String, String> turnedOffBy,
                                  Consumer<String> warn) {
        boolean existed = Files.exists(file);
        CommentedConfig config = build(file);
        String unusable = null;
        try {
            ((CommentedFileConfig) config).load();
            Object version = config.get("version");
            if (existed && !Integer.valueOf(VERSION).equals(version)) {
                unusable = "Config version " + version + " is not " + VERSION;
            }
        } catch (RuntimeException e) {
            unusable = "Config file cannot be read (" + e.getMessage() + ")";
        }
        if (unusable != null) {
            ((CommentedFileConfig) config).close();
            String backup = setAside(file);
            if (backup != null) {
                warn.accept(unusable + ": kept as " + backup + ", starting from defaults");
                config = build(file);
            } else {
                warn.accept(unusable + " and cannot be moved: left as it is, defaults apply");
                config = CommentedConfig.inMemory();
            }
        }
        config.set("version", VERSION);
        ConfigFile opened = new ConfigFile(config, override, turnedOffBy, warn);
        opened.read.add("version");
        return opened;
    }

    private static CommentedFileConfig build(Path file) {
        return CommentedFileConfig.builder(file).preserveInsertionOrder().sync().build();
    }

    /**
     * Writes one value into the file, for a choice made while the game runs. The rest of the file stays as it is,
     * comments included.
     */
    public static void store(Path file, String key, Object value, Consumer<String> warn) {
        try (CommentedFileConfig config = build(file)) {
            config.load();
            config.set(key, value);
            config.save();
        } catch (RuntimeException e) {
            warn.accept("Cannot write " + key + " to the config file (" + e.getMessage() + ")");
        }
    }

    /** The name the file was moved to, or {@code null} if it cannot be moved. */
    private static String setAside(Path file) {
        Path backup = file.resolveSibling(file.getFileName() + ".bak");
        try {
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            return null;
        }
        return backup.getFileName().toString();
    }

    public boolean getBoolean(String key, boolean def, String comment) {
        boolean value = value(key, def, comment, text -> switch (text.toLowerCase(Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> null;
        });
        String mod = turnedOffBy.get(key);
        if (mod == null) {
            return value;
        }
        config.setComment(key, comment(def, comment) + "\n Turned off by " + mod);
        return false;
    }

    public long getLong(String key, long def, long min, long max, String comment) {
        return value(key, def, comment, text -> {
            try {
                long number = Long.parseLong(text.trim());
                return number < min || number > max ? null : number;
            } catch (NumberFormatException e) {
                return null;
            }
        });
    }

    public <E extends Enum<E>> E getEnum(String key, E def, String comment) {
        return value(key, def, comment, text -> {
            for (E constant : def.getDeclaringClass().getEnumConstants()) {
                if (constant.name().equalsIgnoreCase(text.trim())) {
                    return constant;
                }
            }
            return null;
        });
    }

    /** Names separated by commas, none by default; one unknown name and the whole value is refused. */
    public <E extends Enum<E>> Set<E> getEnumSet(String key, Class<E> type, String comment) {
        return value(key, EnumSet.noneOf(type), comment, text -> {
            EnumSet<E> named = EnumSet.noneOf(type);
            for (String name : text.split(",")) {
                if (name.isBlank()) {
                    continue;
                }
                try {
                    named.add(Enum.valueOf(type, name.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
            return named;
        });
    }

    /** The mod that turned this key off, or {@code null}. */
    public String disabledBy(String key) {
        return turnedOffBy.get(key);
    }

    private <T> T value(String key, T def, String comment, Function<String, T> parse) {
        read.add(key);
        requireSections(key);
        if (!config.contains(key)) {
            config.set(key, DEFAULT);
        }
        config.setComment(key, comment(def, comment));
        String forced = override.apply(key);
        Object raw = forced != null ? forced : config.get(key);
        String text = String.valueOf(raw);
        if (text.equals(DEFAULT)) {
            return def;
        }
        T parsed = parse.apply(text);
        if (parsed == null) {
            warn.accept("Invalid value for " + key + ": " + text + ", using " + def);
            if (forced == null) {
                config.set(key, DEFAULT);
            }
            return def;
        }
        return parsed;
    }

    /** A value written where a section belongs, such as {@code threads = 4}, would make every key under it fail. */
    private void requireSections(String key) {
        for (int dot = key.indexOf('.'); dot >= 0; dot = key.indexOf('.', dot + 1)) {
            String section = key.substring(0, dot);
            if (config.contains(section) && !(config.get(section) instanceof CommentedConfig)) {
                warn.accept("Invalid value for " + section + ": " + config.get(section) + " (a section is expected),"
                        + " ignored");
                config.remove(section);
            }
        }
    }

    private static String comment(Object def, String comment) {
        String shown = def instanceof Enum<?> constant ? constant.name().toLowerCase(Locale.ROOT)
                : def instanceof Set<?> set && set.isEmpty() ? "none" : String.valueOf(def);
        return " (Default: " + shown + ") " + comment;
    }

    /** Removes the keys that were never read, then writes the file. */
    public void save() {
        purge("", config);
        if (!(config instanceof CommentedFileConfig file)) {
            return;
        }
        try {
            file.save();
        } catch (RuntimeException e) {
            warn.accept("Config file cannot be written (" + e.getMessage() + ")");
        } finally {
            file.close();
        }
    }

    private void purge(String prefix, CommentedConfig section) {
        for (Iterator<? extends CommentedConfig.Entry> entries = section.entrySet().iterator(); entries.hasNext(); ) {
            CommentedConfig.Entry entry = entries.next();
            String key = prefix + entry.getKey();
            if (entry.getValue() instanceof CommentedConfig child) {
                purge(key + ".", child);
                if (child.isEmpty()) {
                    entries.remove();
                }
            } else if (!read.contains(key)) {
                entries.remove();
            }
        }
    }
}
