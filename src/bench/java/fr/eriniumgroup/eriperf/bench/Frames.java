package fr.eriniumgroup.eriperf.bench;

import java.util.Arrays;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/**
 * Images rendues par le client pendant une passe. Le fil du serveur ouvre et ferme la passe,
 * le fil de rendu note chaque image ; sur un serveur dédié, aucune image n'arrive.
 */
public final class Frames {
    /** Images par seconde : en moyenne, et sur les 1 % d'images les plus lentes (au moins une). */
    public record Fps(int images, double mean, double low1) {
        public JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("images", images);
            addRate(json, "moyenne", mean);
            addRate(json, "lentes1pc", low1);
            return json;
        }

        private void addRate(JsonObject json, String name, double rate) {
            if (images == 0) {
                json.add(name, JsonNull.INSTANCE);
            } else {
                json.addProperty(name, Math.round(rate * 1000) / 1000.0);
            }
        }
    }

    /** Durées en nanosecondes entre deux images de la passe. */
    private long[] durations = new long[4096];
    private int count;
    private long previous;
    private boolean active;
    private boolean first;

    public synchronized void begin() {
        count = 0;
        active = true;
        first = true;
    }

    public synchronized void frame(long nanos) {
        if (!active) {
            return;
        }
        if (!first) {
            if (count == durations.length) {
                durations = Arrays.copyOf(durations, count * 2);
            }
            durations[count++] = nanos - previous;
        }
        first = false;
        previous = nanos;
    }

    public synchronized Fps end() {
        active = false;
        long[] sorted = Arrays.copyOf(durations, count);
        Arrays.sort(sorted);
        int slowest = (count + 99) / 100;
        return new Fps(count, rate(sorted, 0), rate(sorted, count - slowest));
    }

    private static double rate(long[] durations, int from) {
        long total = 0;
        for (int i = from; i < durations.length; i++) {
            total += durations[i];
        }
        return total > 0 ? (durations.length - from) * 1e9 / total : 0;
    }
}
