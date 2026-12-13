package fr.eriniumgroup.eriperf.compare;

import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ligne de commande. Code de sortie : 0 conforme, 1 échec, 2 mauvaise utilisation. */
public final class Main {
    private static final String USAGE = "Usage : --snapshot FULL|CARVERS|EXACT --dimension minecraft:overworld "
            + "--area x0,z0,x1,z1 --ref <monde> [--ref <monde>...] [--biome-ref <monde>...] --candidate <monde>\n"
            + "  --area : coordonnées de chunks, bornes incluses. FULL demande au moins 3 --ref ; EXACT compare un monde relu à l'original.\n"
            + "  --biome-ref : autre monde du jeu seul, à n'importe quel état, dont seuls les biomes comptent.";
    private static final List<String> SINGLE_OPTIONS = List.of("--snapshot", "--dimension", "--area", "--candidate");

    private Main() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            Map<String, String> options = new HashMap<>();
            List<Path> references = new ArrayList<>();
            List<Path> biomeReferences = new ArrayList<>();
            for (int i = 0; i < args.length; i += 2) {
                String name = args[i];
                if (!name.equals("--ref") && !name.equals("--biome-ref") && !SINGLE_OPTIONS.contains(name)) {
                    throw new IllegalArgumentException("option inconnue : " + name);
                }
                if (i + 1 == args.length) {
                    throw new IllegalArgumentException("valeur manquante après " + name);
                }
                if (name.equals("--ref")) {
                    references.add(Path.of(args[i + 1]));
                } else if (name.equals("--biome-ref")) {
                    biomeReferences.add(Path.of(args[i + 1]));
                } else if (options.put(name, args[i + 1]) != null) {
                    throw new IllegalArgumentException("option répétée : " + name);
                }
            }
            for (String name : SINGLE_OPTIONS) {
                if (!options.containsKey(name)) {
                    throw new IllegalArgumentException("option manquante : " + name);
                }
            }
            ResourceLocation dimension = ResourceLocation.tryParse(options.get("--dimension"));
            if (dimension == null) {
                throw new IllegalArgumentException("dimension invalide : " + options.get("--dimension"));
            }

            Verdict verdict = Verdict.judge(Verdict.Snapshot.valueOf(options.get("--snapshot")), references,
                    biomeReferences, Path.of(options.get("--candidate")), dimension, Area.parse(options.get("--area")));
            out.print(verdict.report());
            return verdict.passed() ? 0 : 1;
        } catch (IllegalArgumentException e) {
            err.println("Erreur : " + e.getMessage());
            err.println(USAGE);
            return 2;
        } catch (IOException | RuntimeException e) {
            err.println("Échec de la comparaison : " + e);
            return 1;
        }
    }
}
