package fr.eriniumgroup.eriperf.serverutils;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import fr.eriniumgroup.eriperf.EriPerf;
import fr.eriniumgroup.eriperf.base.LoadingPace;
import fr.eriniumgroup.eriperf.base.LoadingPreset;
import fr.eriniumgroup.eriperf.base.ModModule;
import fr.eriniumgroup.eriperf.base.Monitor;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.base.counters.Report;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/** {@code /eriperf}, for operators; {@code loading} also for the owner of a single player world. C2ME's {@code notick} sub command arrives with the no-tick view distance. */
public final class EriPerfCommands {
    private EriPerfCommands() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("eriperf")
                .then(Commands.literal("stats").requires(source -> source.hasPermission(2))
                        .executes(context -> send(context, stats())))
                .then(Commands.literal("modules").requires(source -> source.hasPermission(2))
                        .executes(context -> send(context, EriPerf.summary())))
                .then(loading()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> loading() {
        LiteralArgumentBuilder<CommandSourceStack> loading = Commands.literal("loading")
                .requires(source -> source.hasPermission(2) || ownsTheWorld(source))
                .executes(context -> send(context, pace()))
                .then(Commands.argument("chunksPerSecond", IntegerArgumentType.integer(0, 100_000))
                        .executes(context -> choose(context,
                                IntegerArgumentType.getInteger(context, "chunksPerSecond"))));
        for (LoadingPreset preset : LoadingPreset.values()) {
            loading.then(Commands.literal(preset.word())
                    .executes(context -> choose(context, preset.chunksPerSecond())));
        }
        return loading;
    }

    /** A single player without cheats has no operator level. */
    private static boolean ownsTheWorld(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null && source.getServer().isSingleplayerOwner(player.getGameProfile());
    }

    private static int choose(CommandContext<CommandSourceStack> context, int chunksPerSecond) {
        Settings.chooseChunksPerSecond(chunksPerSecond);
        return send(context, pace());
    }

    private static List<String> pace() {
        int chunksPerSecond = LoadingPace.players().chunksPerSecond();
        LoadingPreset preset = LoadingPreset.of(chunksPerSecond);
        return List.of("Chunk loading: " + (preset == null ? "custom" : preset.word())
                + (chunksPerSecond == 0 ? " (as fast as the machine can)"
                : " (" + chunksPerSecond + " chunks per second at most)"));
    }

    private static List<String> stats() {
        if (!Settings.get().counters()) {
            return List.of("Counters are off (counters.enabled or base.enabled in config/eriperf.toml)");
        }
        return Report.lines(Monitor.COUNTERS, System.nanoTime());
    }

    private static int send(CommandContext<CommandSourceStack> context, List<String> lines) {
        if (Settings.get().debug(ModModule.SERVER_UTILS)) {
            EriPerf.LOGGER.info("EriPerf: /{} by {}", context.getInput(), context.getSource().getTextName());
        }
        lines.forEach(line -> context.getSource().sendSuccess(() -> Component.literal(line), false));
        return lines.size();
    }
}
