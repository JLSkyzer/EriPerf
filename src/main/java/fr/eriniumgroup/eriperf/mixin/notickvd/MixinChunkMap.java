/*
 * Ported from C2ME (c2me-notickvd), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.notickvd;

import com.mojang.datafixers.util.Either;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.notickvd.NoTickChunkMap;
import fr.eriniumgroup.eriperf.notickvd.NoTickChunks;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A chunk goes to the players as soon as it is complete, whether it ticks or not. */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap implements NoTickChunkMap {
    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    @Final
    private ThreadedLevelLightEngine lightEngine;

    @Shadow
    @Final
    private BlockableEventLoop<Runnable> mainThreadExecutor;

    @Shadow
    @Nullable
    protected abstract ChunkHolder getUpdatingChunkIfPresent(long pos);

    @Shadow
    public abstract List<ServerPlayer> getPlayers(ChunkPos pos, boolean onlyOnBorder);

    @Shadow
    private void playerLoadedChunk(ServerPlayer player, MutableObject<ClientboundLevelChunkWithLightPacket> packet,
                                   LevelChunk chunk) {
    }

    @Override
    public ChunkHolder eriperf$updatingHolder(long pos) {
        return getUpdatingChunkIfPresent(pos);
    }

    @ModifyArg(method = "setViewDistance", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;clamp(III)I"),
            index = 2)
    private int eriperf$allowFartherViews(int highest) {
        return 251;
    }

    @Redirect(method = "updateChunkTracking", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkHolder;getTickingChunk()Lnet/minecraft/world/level/chunk/LevelChunk;"))
    private LevelChunk eriperf$sendCompleteChunks(ChunkHolder holder) {
        return NoTickChunks.accessible(holder);
    }

    @Inject(method = "prepareAccessibleChunk", at = @At("RETURN"))
    private void eriperf$sendWhenComplete(ChunkHolder holder,
            CallbackInfoReturnable<CompletableFuture<Either<LevelChunk, ChunkHolder.ChunkLoadingFailure>>> cir) {
        cir.getReturnValue().thenAccept(either -> either.ifLeft(chunk -> {
            List<ServerPlayer> watching = getPlayers(chunk.getPos(), false);
            if (watching.isEmpty()) {
                return;
            }
            Runnable send = () -> {
                // Those still in range: a player who left was already told to forget the chunk.
                List<ServerPlayer> still = getPlayers(chunk.getPos(), false);
                MutableObject<ClientboundLevelChunkWithLightPacket> packet = new MutableObject<>();
                for (ServerPlayer player : watching) {
                    if (still.contains(player)) {
                        playerLoadedChunk(player, packet, chunk);
                    }
                }
            };
            if (Settings.get().noTickCompatibilityMode()) {
                this.mainThreadExecutor.tell(send);
            } else {
                send.run();
            }
        }));
    }

    /**
     * The chunk was sent when it became complete. Sent again when it starts ticking only if asked, without telling the
     * mods a second time that the player watches it. The lambda of {@code prepareTickingChunk}.
     */
    @Redirect(method = {"lambda$prepareTickingChunk$44", "m_214908_"}, remap = false, require = 1,
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/server/level/ChunkMap;playerLoadedChunk("
                    + "Lnet/minecraft/server/level/ServerPlayer;Lorg/apache/commons/lang3/mutable/MutableObject;"
                    + "Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
    private void eriperf$doNotSendTwice(ChunkMap map, ServerPlayer player,
                                        MutableObject<ClientboundLevelChunkWithLightPacket> packet, LevelChunk chunk) {
        if (Settings.get().noTickEnsureChunkCorrectness()) {
            if (packet.getValue() == null) {
                packet.setValue(new ClientboundLevelChunkWithLightPacket(chunk, this.lightEngine, null, null));
            }
            player.trackChunk(chunk.getPos(), packet.getValue());
        }
    }
}
