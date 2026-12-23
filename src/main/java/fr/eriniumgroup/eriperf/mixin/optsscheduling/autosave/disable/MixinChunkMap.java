/*
 * Ported from C2ME (c2me-opts-scheduling, disable_vanilla_mid_tick_autosave),
 * Copyright (c) 2021-2024 ishland and contributors, MIT License. See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.optsscheduling.autosave.disable;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The game saves up to 20 changed chunks on every tick, at the end of its unloading: it is given none to look at. */
@Mixin(ChunkMap.class)
public abstract class MixinChunkMap {
    @Unique
    private static final Long2ObjectLinkedOpenHashMap<ChunkHolder> eriperf$NONE = new Long2ObjectLinkedOpenHashMap<>();

    @Redirect(method = "processUnloads", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/server/level/ChunkMap;visibleChunkMap:Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;"))
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> eriperf$noSaveWhileUnloading(ChunkMap map) {
        return eriperf$NONE;
    }
}
