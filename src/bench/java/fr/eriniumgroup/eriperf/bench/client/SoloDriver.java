package fr.eriniumgroup.eriperf.bench.client;

import java.util.function.BooleanSupplier;

import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.bench.Frames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;

/**
 * Mène seul le client de mesure, image par image : du menu titre, il crée le monde à graine fixe (ou rouvre
 * celui d'un passage précédent en mode {@code reload} ; le mode {@code walk} prend l'un ou l'autre), laisse la mesure se faire sur le serveur intégré en
 * comptant les images, puis ferme le monde et quitte le jeu. La souris n'est jamais capturée.
 */
public final class SoloDriver {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long MINUTE = 60_000_000_000L;

    private enum Step { TITLE, LOADING, MEASURING, CLOSING }

    private final Frames frames;
    private final BooleanSupplier finished;
    private Step step = Step.TITLE;
    private long stepStart = System.nanoTime();
    /** Créer ou fermer un monde rend des images avant de rendre la main : elles ne doivent rien rejouer. */
    private boolean busy;

    private SoloDriver(Frames frames, BooleanSupplier finished) {
        this.frames = frames;
        this.finished = finished;
    }

    public static void start(Frames frames, BooleanSupplier finished) {
        MinecraftForge.EVENT_BUS.register(new SoloDriver(frames, finished));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onFrame(TickEvent.RenderTickEvent event) {
        releaseMouse();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        frames.frame(System.nanoTime());
        if (busy) {
            return;
        }
        busy = true;
        try {
            advance(Minecraft.getInstance());
        } catch (RuntimeException e) {
            LOGGER.error("[BENCH] pilotage du client", e);
            fail(Minecraft.getInstance(), e.toString());
        } finally {
            busy = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onClientTick(TickEvent.ClientTickEvent event) {
        releaseMouse();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onScreenClosing(ScreenEvent.Closing event) {
        releaseMouse();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onClick(InputEvent.MouseButton.Pre event) {
        // Un clic dans le monde capturerait la souris.
        if (Minecraft.getInstance().screen == null) {
            event.setCanceled(true);
        }
    }

    /** Une fenêtre qui se croit inactive ne capture jamais la souris de la personne devant le PC. */
    private static void releaseMouse() {
        Minecraft mc = Minecraft.getInstance();
        mc.setWindowActive(false);
        if (mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.releaseMouse();
        }
    }

    private void advance(Minecraft mc) {
        switch (step) {
            case TITLE -> {
                if (mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                    openWorld(mc);
                } else {
                    giveUpAfter(mc, 10, "menu titre absent");
                }
            }
            case LOADING -> {
                if (mc.level != null && mc.player != null && mc.getSingleplayerServer() != null && mc.screen == null) {
                    enter(Step.MEASURING);
                    log("monde ouvert, mesure en cours");
                } else {
                    giveUpAfter(mc, 5, "monde non chargé");
                }
            }
            case MEASURING -> {
                if (finished.getAsBoolean()) {
                    close(mc);
                } else if (mc.level == null || mc.getSingleplayerServer() == null) {
                    fail(mc, "le monde s'est fermé avant la fin, écran " + screenName(mc));
                } else {
                    // L'écran de pause arrêterait le serveur intégré.
                    Screen screen = mc.screen;
                    if (screen != null && screen.isPauseScreen()) {
                        mc.setScreen(null);
                    }
                    mc.getToasts().clear();
                }
            }
            case CLOSING -> { }
        }
    }

    private void openWorld(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        String world = System.getProperty("bench.world", "");
        if (world.isEmpty()) {
            throw new IllegalStateException("bench.world est vide");
        }
        boolean exists = mc.getLevelSource().levelExists(world);
        String mode = System.getProperty("bench.mode", "gen");
        System.setProperty("bench.world.existed", Boolean.toString(exists));
        boolean reload = mode.equals("walk") ? exists : mode.equals("reload");
        if (exists != reload) {
            throw new IllegalStateException(reload ? "aucun monde à relire : " + world
                    : "le monde " + world + " existe déjà : ses chunks ne seraient pas neufs");
        }
        enter(Step.LOADING);
        if (reload) {
            log("ouverture du monde " + world);
            mc.createWorldOpenFlows().loadLevel(mc.screen, world);
        } else {
            log("création du monde " + world);
            createWorld(mc, world);
        }
    }

    /** Mêmes réglages que le serveur dédié : normal, difficulté facile, structures, graine donnée. */
    private static void createWorld(Minecraft mc, String world) {
        String seed = System.getProperty("bench.seed", "4815162342");
        WorldOptions options = new WorldOptions(WorldOptions.parseSeed(seed)
                .orElseThrow(() -> new IllegalStateException("bench.seed est vide")), true, false);
        GameRules rules = new GameRules();
        // Même point d'apparition et même ciel à chaque passage, pour comparer les images par seconde.
        rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0, null);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        // Créatif : personne ne joue, le joueur ne doit pas mourir pendant la mesure.
        LevelSettings settings = new LevelSettings(world, GameType.CREATIVE, false, Difficulty.EASY, false, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(world, settings, options, WorldPresets::createNormalWorldDimensions);
    }

    /** « Sauvegarder et quitter », comme le menu de pause, puis arrêt du jeu. */
    private void close(Minecraft mc) {
        enter(Step.CLOSING);
        if (mc.level != null) {
            mc.level.disconnect();
            // Rend la main quand le serveur intégré a fini d'écrire le monde.
            mc.clearLevel(new GenericDirtMessageScreen(Component.translatable("menu.savingLevel")));
        }
        // Sans accent : tools/bench.ps1 cherche cette ligne dans le journal.
        log("SOLO FERME");
        mc.stop();
    }

    private void giveUpAfter(Minecraft mc, int minutes, String reason) {
        if (System.nanoTime() - stepStart > minutes * MINUTE) {
            fail(mc, reason + " après " + minutes + " min, écran " + screenName(mc));
        }
    }

    private void fail(Minecraft mc, String reason) {
        LOGGER.error("[BENCH] ECHEC SOLO : {}", reason);
        enter(Step.CLOSING);
        mc.stop();
    }

    private void enter(Step next) {
        step = next;
        stepStart = System.nanoTime();
    }

    private static String screenName(Minecraft mc) {
        return mc.screen == null ? "aucun" : mc.screen.getClass().getName();
    }

    private static void log(String message) {
        LOGGER.info("[BENCH] {}", message);
    }
}
