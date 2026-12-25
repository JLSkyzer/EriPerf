package fr.eriniumgroup.eriperf.mixin.optsscheduling.loadingpace;

import fr.eriniumgroup.eriperf.base.LoadingPace;
import fr.eriniumgroup.eriperf.base.PacedTasks;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Consumer;

/**
 * The chunks a player's own tickets ask for (within the simulation distance) follow {@link LoadingPace}: the tickets
 * are added at that pace, in the game's own order.
 */
@Mixin(DistanceManager.class)
public abstract class MixinDistanceManager {
    @Unique
    private PacedTasks eriperf$playerTickets;

    @ModifyArg(method = "<init>", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/thread/ProcessorHandle;of(Ljava/lang/String;Ljava/util/function/Consumer;)Lnet/minecraft/util/thread/ProcessorHandle;"))
    private Consumer<Runnable> eriperf$paced(Consumer<Runnable> game) {
        this.eriperf$playerTickets = new PacedTasks(game, LoadingPace.players());
        return this.eriperf$playerTickets;
    }

    @Inject(method = "runAllUpdates", at = @At("HEAD"))
    private void eriperf$addHeldTickets(ChunkMap map, CallbackInfoReturnable<Boolean> cir) {
        this.eriperf$playerTickets.drain();
    }
}
