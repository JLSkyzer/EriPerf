package fr.eriniumgroup.eriperf.bench;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Écrit {@code options.txt} dans le dossier du client de mesure avant le lancement du jeu (tâche Gradle
 * {@code prepareBenchClient}) : le jeu le lit avant de charger le moindre mod.
 */
public final class ClientOptions {
    /** Version des données de Minecraft 1.20.1 ({@code world_version} de version.json). */
    private static final String VERSION = "version:3465";
    private static final Map<String, String> FORCED = forced();

    private static Map<String, String> forced() {
        Map<String, String> settings = new LinkedHashMap<>();
        // Sans personne devant : ni pause au focus perdu, ni question du narrateur, ni plein écran.
        settings.put("pauseOnLostFocus", "false");
        settings.put("onboardAccessibility", "false");
        settings.put("narrator", "0");
        settings.put("fullscreen", "false");
        // Le serveur intégré prend ses distances ici : les mêmes que celles du serveur dédié.
        settings.put("renderDistance", env("BENCH_RENDER_DISTANCE", "12"));
        settings.put("simulationDistance", env("BENCH_SIMULATION_DISTANCE", "10"));
        // Images par seconde sans plafond (260 : « illimité ») ni synchronisation à l'écran.
        settings.put("enableVsync", "false");
        settings.put("maxFps", "260");
        // Comme sync-chunk-writes=true côté serveur.
        settings.put("syncChunkWrites", "true");
        settings.put("tutorialStep", "none");
        settings.put("soundCategory_master", "0.0");
        return settings;
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** Impose les réglages de mesure et garde toutes les autres lignes. */
    static String merge(String existing) {
        Map<String, String> missing = new LinkedHashMap<>(FORCED);
        List<String> lines = new ArrayList<>();
        boolean versioned = false;
        for (String line : existing.replace("﻿", "").lines().toList()) {
            int colon = line.indexOf(':');
            String key = colon < 0 ? line : line.substring(0, colon);
            versioned |= key.equals("version");
            String value = missing.remove(key);
            if (value != null) {
                lines.add(key + ":" + value);
            } else if (!FORCED.containsKey(key)) {
                lines.add(line);
            }
        }
        if (!versioned) {
            lines.add(0, VERSION);
        }
        missing.forEach((key, value) -> lines.add(key + ":" + value));
        return String.join("\n", lines) + "\n";
    }

    /** Argument : le dossier de lancement du client. */
    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        Files.createDirectories(folder);
        Path file = folder.resolve("options.txt");
        String existing = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        Files.writeString(file, merge(existing), StandardCharsets.UTF_8);
    }
}
