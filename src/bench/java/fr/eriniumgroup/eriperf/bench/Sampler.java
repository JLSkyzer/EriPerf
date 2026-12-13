package fr.eriniumgroup.eriperf.bench;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Relève toutes les 50 ms, au même instant, ce que font les fils de fond, le fil serveur et les fils d'E/S. */
final class Sampler extends Thread {
    private volatile boolean active;
    private int samples;
    private final Map<Integer, Integer> busyWorkers = new TreeMap<>();
    /** Étape vers {somme des fils, relevés avec au moins 1, relevés avec au moins 2} (fils de fond). */
    private final Map<String, long[]> stages = new TreeMap<>();
    private final Map<String, Integer> serverThread = new TreeMap<>();
    private final Map<String, Integer> ioThreads = new TreeMap<>();

    Sampler() {
        super("eriperfbench-releves");
        setDaemon(true);
    }

    synchronized void begin() {
        samples = 0;
        busyWorkers.clear();
        stages.clear();
        serverThread.clear();
        ioThreads.clear();
        active = true;
    }

    synchronized JsonObject end() {
        active = false;
        JsonObject result = new JsonObject();
        result.addProperty("releves", samples);
        JsonObject busy = new JsonObject();
        busyWorkers.forEach((count, seen) -> busy.addProperty(Integer.toString(count), seen));
        result.add("fondOccupes", busy);
        JsonObject parts = new JsonObject();
        stages.forEach((stage, totals) -> {
            JsonArray shares = new JsonArray();
            for (long total : totals) {
                shares.add(Math.round(total * 1000.0 / samples) / 1000.0);
            }
            parts.add(stage, shares);
        });
        result.add("etapes", parts);
        JsonObject main = new JsonObject();
        serverThread.forEach(main::addProperty);
        result.add("serveur", main);
        JsonObject io = new JsonObject();
        ioThreads.forEach(io::addProperty);
        result.add("es", io);
        return result;
    }

    @Override
    public void run() {
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        while (true) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                return;
            }
            if (!active) {
                continue;
            }
            ThreadInfo[] infos = bean.getThreadInfo(bean.getAllThreadIds(), 96);
            synchronized (this) {
                if (active) {
                    count(infos);
                }
            }
        }
    }

    private void count(ThreadInfo[] infos) {
        samples++;
        int busy = 0;
        Map<String, Integer> here = new TreeMap<>();
        for (ThreadInfo info : infos) {
            if (info == null) {
                continue;
            }
            String name = info.getThreadName();
            boolean worker = name.startsWith("Worker-Main");
            boolean main = name.equals("Server thread");
            boolean io = name.startsWith("IO-Worker") || name.startsWith("Worker-IO");
            if (!worker && !main && !io) {
                continue;
            }
            String stage = stageOf(info);
            if (main) {
                serverThread.merge(stage, 1, Integer::sum);
            } else if (io) {
                if (!stage.equals("au repos")) {
                    ioThreads.merge(stage, 1, Integer::sum);
                }
            } else if (!stage.equals("au repos")) {
                busy++;
                here.merge(stage, 1, Integer::sum);
                if (stage.startsWith("serie:")) {
                    here.merge("TOUTE la file worldgen (serie)", 1, Integer::sum);
                }
            }
        }
        busyWorkers.merge(busy, 1, Integer::sum);
        here.forEach((stage, threads) -> {
            long[] totals = stages.computeIfAbsent(stage, k -> new long[3]);
            totals[0] += threads;
            totals[1]++;
            if (threads >= 2) {
                totals[2]++;
            }
        });
    }

    private static String stageOf(ThreadInfo info) {
        StackTraceElement[] stack = info.getStackTrace();
        String top = stack.length == 0 ? "" : stack[0].getClassName() + "." + stack[0].getMethodName();
        boolean parked = top.endsWith("Unsafe.park") || top.endsWith("Object.wait") || top.endsWith("Thread.sleep");
        String found = null;
        for (StackTraceElement frame : stack) {
            String owner = frame.getClassName();
            String method = frame.getMethodName();
            if (method.equals("doFill")) {
                found = "parallele:terrain (bruit)";
            } else if (method.equals("doCreateBiomes")) {
                found = "parallele:biomes";
            } else if (method.equals("buildSurface")) {
                found = "serie:surface";
            } else if (method.equals("applyCarvers")) {
                found = "serie:grottes (carvers)";
            } else if (method.equals("applyBiomeDecoration")) {
                found = "serie:decoration (features)";
            } else if (method.equals("createStructures")) {
                found = "serie:departs de structures";
            } else if (method.equals("createReferences")) {
                found = "serie:references de structures";
            } else if (method.equals("spawnOriginalMobs")) {
                found = "serie:apparition initiale";
            } else if (owner.startsWith("net.minecraft.world.level.lighting") || owner.endsWith("ThreadedLevelLightEngine")) {
                found = "lumiere";
            } else if (owner.endsWith("chunk.storage.ChunkSerializer")) {
                found = method.startsWith("write") ? "serialisation (sauvegarde)" : "deserialisation (lecture)";
            } else if (owner.endsWith("datafix.DataFixers") || owner.startsWith("com.mojang.datafixers.DataFixerUpper")) {
                found = "datafixer";
            } else if (owner.startsWith("net.minecraft.world.level.chunk.storage.RegionFile")) {
                found = "fichier region";
            } else if (owner.equals("net.minecraft.nbt.NbtIo")) {
                found = "NBT";
            }
            if (found != null) {
                break;
            }
        }
        if (parked) {
            // Parqué sans étape en cours : au repos ; parqué au milieu d'une étape : en attente.
            return found != null ? "en attente dans " + found.substring(found.indexOf(':') + 1) : "au repos";
        }
        if (found != null) {
            return found;
        }
        for (StackTraceElement frame : stack) {
            String owner = frame.getClassName();
            if (owner.startsWith("net.minecraft.server.level.")) {
                return "ordonnancement des chunks (" + owner.substring(owner.lastIndexOf('.') + 1) + ")";
            }
        }
        return "autre";
    }
}
