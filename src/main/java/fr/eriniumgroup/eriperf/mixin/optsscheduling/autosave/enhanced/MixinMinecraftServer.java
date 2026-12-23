/*
 * Ported from C2ME (c2me-opts-scheduling, enhanced_autosave.MixinMinecraftServer),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.autosave.enhanced;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.eriniumgroup.eriperf.opts.scheduling.AutoSavingChunkMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** With nothing else to run and time before the next tick, one changed chunk is saved. */
@Mixin(MinecraftServer.class)
public abstract class MixinMinecraftServer {
    @Shadow
    private boolean haveTime() {
        throw new AssertionError();
    }

    @Shadow
    public abstract Iterable<ServerLevel> getAllLevels();

    @ModifyReturnValue(method = "pollTaskInternal", at = @At("RETURN"))
    private boolean eriperf$saveWhileThereIsTime(boolean ran) {
        if (ran || !haveTime()) {
            return ran;
        }
        for (ServerLevel level : getAllLevels()) {
            // "save-off" stops these saves too: C2ME does not look at it.
            if (!level.noSave && ((AutoSavingChunkMap) level.getChunkSource().chunkMap).eriperf$saveOneChangedChunk()) {
                return true;
            }
        }
        return false;
    }
}
