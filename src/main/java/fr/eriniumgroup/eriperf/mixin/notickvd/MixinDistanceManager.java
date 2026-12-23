/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.notickvd;

import fr.eriniumgroup.eriperf.notickvd.NoOPTickingMap;
import fr.eriniumgroup.eriperf.notickvd.NoTickChunkMap;
import fr.eriniumgroup.eriperf.notickvd.NoTickDistanceManager;
import fr.eriniumgroup.eriperf.notickvd.NoTickSystem;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TickingTracker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Player tickets cover the simulation distance; the view distance goes to {@link NoTickSystem}, which loads the rest
 * without letting it tick.
 */
@Mixin(DistanceManager.class)
public abstract class MixinDistanceManager implements NoTickDistanceManager {
    @Shadow
    private long ticketTickCounter;

    @Shadow
    @Final
    @Mutable
    private TickingTracker tickingTicketsTracker;

    @Shadow
    protected abstract void updatePlayerTickets(int viewDistance);

    @Unique
    private NoTickSystem eriperf$noTick;
    @Unique
    private long eriperf$lastTick = -1;
    @Unique
    private boolean eriperf$forSimulation;
    @Unique
    private int eriperf$simulation = Integer.MAX_VALUE;
    @Unique
    private int eriperf$view = Integer.MAX_VALUE;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void eriperf$start(CallbackInfo ci) {
        this.eriperf$noTick = new NoTickSystem((DistanceManager) (Object) this);
        this.tickingTicketsTracker = new NoOPTickingMap(this.eriperf$noTick);
    }

    @Inject(method = "addPlayer", at = @At("TAIL"))
    private void eriperf$playerArrived(SectionPos pos, ServerPlayer player, CallbackInfo ci) {
        this.eriperf$noTick.addPlayerSource(pos.chunk());
    }

    /** Only once the last player has left the chunk. */
    @Inject(method = "removePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/DistanceManager$FixedPlayerDistanceChunkTracker;update(JIZ)V",
            ordinal = 0, shift = At.Shift.AFTER))
    private void eriperf$playerLeft(SectionPos pos, ServerPlayer player, CallbackInfo ci) {
        this.eriperf$noTick.removePlayerSource(pos.chunk());
    }

    @Inject(method = "purgeStaleTickets", at = @At("TAIL"))
    private void eriperf$purgeToo(CallbackInfo ci) {
        this.eriperf$noTick.purge(this.ticketTickCounter);
    }

    @Inject(method = "runAllUpdates", at = @At("HEAD"))
    private void eriperf$addWaitingTickets(ChunkMap map, CallbackInfoReturnable<Boolean> cir) {
        this.eriperf$noTick.holders(((NoTickChunkMap) map)::eriperf$updatingHolder);
        this.eriperf$noTick.beforeTicketTicks();
    }

    @Inject(method = "runAllUpdates", at = @At("RETURN"))
    private void eriperf$afterUpdates(ChunkMap map, CallbackInfoReturnable<Boolean> cir) {
        this.eriperf$noTick.afterTicketTicks();
        if (this.eriperf$lastTick != this.ticketTickCounter) {
            this.eriperf$lastTick = this.ticketTickCounter;
            this.eriperf$noTick.tick();
        }
    }

    @Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)V", at = @At("TAIL"))
    private void eriperf$ticketAdded(long pos, Ticket<?> ticket, CallbackInfo ci) {
        this.eriperf$noTick.onTicketAdded(pos, ticket);
    }

    @Inject(method = "removeTicket(JLnet/minecraft/server/level/Ticket;)V", at = @At("TAIL"))
    private void eriperf$ticketRemoved(long pos, Ticket<?> ticket, CallbackInfo ci) {
        this.eriperf$noTick.onTicketRemoved(pos, ticket);
    }

    /** The game's player tickets now cover the simulation distance. */
    @Inject(method = "updateSimulationDistance", at = @At("HEAD"), cancellable = true)
    private void eriperf$simulationDistance(int distance, CallbackInfo ci) {
        this.eriperf$simulation = distance;
        eriperf$coverTheSimulationDistance();
        ci.cancel();
    }

    @Inject(method = "updatePlayerTickets", at = @At("HEAD"), cancellable = true)
    private void eriperf$viewDistance(int distance, CallbackInfo ci) {
        if (!this.eriperf$forSimulation) {
            this.eriperf$view = distance;
            this.eriperf$noTick.setViewDistance(distance);
            eriperf$coverTheSimulationDistance();
            ci.cancel();
        }
    }

    /** Never beyond the view distance: the game alone loads nothing there, so nothing ticks there either. */
    @Unique
    private void eriperf$coverTheSimulationDistance() {
        int distance = Math.min(this.eriperf$simulation, this.eriperf$view);
        if (distance == Integer.MAX_VALUE) {
            return;
        }
        this.eriperf$forSimulation = true;
        try {
            this.updatePlayerTickets(distance);
        } finally {
            this.eriperf$forSimulation = false;
        }
    }

    @Override
    public LongSet eriperf$noTickOnlyChunks() {
        return this.eriperf$noTick.noTickOnlyChunks();
    }
}
