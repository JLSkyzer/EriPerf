package fr.eriniumgroup.eriperf.serverutils;

import com.mojang.brigadier.context.CommandContext;
import fr.eriniumgroup.eriperf.EriPerf;
import fr.eriniumgroup.eriperf.base.ModModule;
import fr.eriniumgroup.eriperf.base.Monitor;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.base.counters.Report;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

/** {@code /eriperf}, for operators. C2ME's {@code notick} sub command arrives with the no-tick view distance. */
public final class EriPerfCommands {
    private EriPerfCommands() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("eriperf")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("stats").executes(context -> send(context, stats())))
                .then(Commands.literal("modules").executes(context -> send(context, EriPerf.summary()))));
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
