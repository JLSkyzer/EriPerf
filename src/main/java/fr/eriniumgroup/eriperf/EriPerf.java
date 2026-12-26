package fr.eriniumgroup.eriperf;

import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.base.CounterEvents;
import fr.eriniumgroup.eriperf.base.ModModule;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.client.LoadingScreen;
import fr.eriniumgroup.eriperf.fastworldgen.FastWorldgenEvents;
import fr.eriniumgroup.eriperf.serverutils.EriPerfCommands;
import fr.eriniumgroup.eriperf.rewrites.chunkserializer.SerializerGuard;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

@Mod(EriPerf.MODID)
public final class EriPerf {
    public static final String MODID = "eriperf";
    public static final Logger LOGGER = LogUtils.getLogger();

    public EriPerf() {
        if (disabled()) {
            LOGGER.info("EriPerf: disabled by -Deriperf.disabled=true");
            return;
        }
        Settings settings = Settings.get();
        summary().forEach(line -> LOGGER.info("EriPerf: {}", line));
        if (settings.counters()) {
            // Our own save listener must not count as a mod's for rewrites-chunk-serializer.
            SerializerGuard.ownListeners(() -> MinecraftForge.EVENT_BUS.register(CounterEvents.class));
        }
        // With the accessor it needs, part of base.
        if (settings.enabled(ModModule.BASE)) {
            MinecraftForge.EVENT_BUS.register(FastWorldgenEvents.class);
        }
        if (settings.enabled(ModModule.SERVER_UTILS)) {
            MinecraftForge.EVENT_BUS.register(EriPerfCommands.class);
        }
        // The "Config" button of the mod list. A plain test of the side: DistExecutor.safeRunWhenOn loads the
        // screen on a dedicated server too in a development environment, and the server stops there.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            LoadingScreen.register();
        }
    }

    /** The whole mod off: the game behaves as without it. Also honoured by {@link MixinPlugin}. */
    static boolean disabled() {
        return Boolean.getBoolean("eriperf.disabled");
    }

    /** What was decided at startup, and why. */
    public static List<String> summary() {
        Settings settings = Settings.get();
        List<String> modules = new ArrayList<>();
        for (ModModule module : ModModule.values()) {
            modules.add(module.id + (settings.enabled(module) ? " on"
                    : " off (" + settings.disabledReason(module) + ")"));
        }
        return List.of(settings.threads().threads() + " worker threads (" + settings.threads().reason()
                        + "), created when first needed",
                "Modules: " + String.join(", ", modules));
    }
}
