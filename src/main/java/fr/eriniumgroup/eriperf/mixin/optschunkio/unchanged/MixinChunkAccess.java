package fr.eriniumgroup.eriperf.mixin.optschunkio.unchanged;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import fr.eriniumgroup.eriperf.opts.chunkio.ChunkReadAsWritten;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.TickContainerAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkAccess.class)
public abstract class MixinChunkAccess implements ChunkReadAsWritten {
    @Unique
    private boolean eriperf$asWritten;

    /** The inhabited time stored for a chunk left on disk, or -1: the game raises it without marking the chunk. */
    @Unique
    private long eriperf$storedInhabitedTime = -1;

    /** The pending ticks stored for it: the game runs them without marking a chunk they do not change. */
    @Unique
    private int eriperf$storedTicks;

    @Shadow
    public abstract void setUnsaved(boolean unsaved);

    @Shadow
    public abstract long getInhabitedTime();

    @Shadow
    public abstract TickContainerAccess<Block> getBlockTicks();

    @Shadow
    public abstract TickContainerAccess<Fluid> getFluidTicks();

    @Override
    public void eriperf$readAsWritten() {
        this.eriperf$asWritten = true;
    }

    @Override
    public void eriperf$keepStored(boolean somethingElseToSave) {
        if (this.eriperf$asWritten && !somethingElseToSave) {
            this.setUnsaved(false);
            this.eriperf$storedInhabitedTime = this.getInhabitedTime();
            this.eriperf$storedTicks = this.eriperf$pendingTicks();
        }
        this.eriperf$asWritten = false;
    }

    @Inject(method = "setUnsaved", at = @At("HEAD"))
    private void eriperf$noLongerAsStored(boolean unsaved, CallbackInfo ci) {
        if (!unsaved) {
            this.eriperf$storedInhabitedTime = -1;
        }
    }

    @ModifyReturnValue(method = "isUnsaved", at = @At("RETURN"))
    private boolean eriperf$changedSince(boolean unsaved) {
        return unsaved || this.eriperf$storedInhabitedTime >= 0
                && (this.getInhabitedTime() != this.eriperf$storedInhabitedTime
                || this.eriperf$pendingTicks() != this.eriperf$storedTicks);
    }

    @Unique
    private int eriperf$pendingTicks() {
        return this.getBlockTicks().count() + this.getFluidTicks().count();
    }
}
