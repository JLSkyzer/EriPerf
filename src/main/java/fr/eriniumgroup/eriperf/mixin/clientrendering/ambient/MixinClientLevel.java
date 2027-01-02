package fr.eriniumgroup.eriperf.mixin.clientrendering.ambient;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.eriniumgroup.eriperf.base.Shortcuts;
import fr.eriniumgroup.eriperf.client.ambient.AmbientBiomes;
import fr.eriniumgroup.eriperf.client.ambient.LevelBiomes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * On each tick the game looks for the biome of more than a thousand blocks drawn around the player, only to ask for its
 * ambient particles, which hardly any biome has outside the Nether.
 */
@Mixin(ClientLevel.class)
public abstract class MixinClientLevel {
    @Unique
    private final AmbientBiomes<Holder<Biome>> eriperf$ambientBiomes =
            new AmbientBiomes<>(new LevelBiomes((Level) (Object) this));

    @Inject(method = "animateTick", at = @At("HEAD"))
    private void eriperf$startAround(int x, int y, int z, CallbackInfo ci) {
        this.eriperf$ambientBiomes.startAround(x, y, z);
    }

    @Inject(method = "animateTick", at = @At("RETURN"))
    private void eriperf$stop(int x, int y, int z, CallbackInfo ci) {
        this.eriperf$ambientBiomes.stop();
    }

    @WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
    private Holder<Biome> eriperf$skipBiomesWithoutParticles(ClientLevel level, BlockPos pos,
                                                             Operation<Holder<Biome>> original) {
        Holder<Biome> nearby = this.eriperf$ambientBiomes.withoutParticles(pos.getX(), pos.getY(), pos.getZ());
        if (nearby == null) {
            return original.call(level, pos);
        }
        if (Shortcuts.VERIFY) {
            Shortcuts.AMBIENT_PARTICLES.same(!LevelBiomes.hasParticles(original.call(level, pos)), pos::toShortString);
        }
        return nearby;
    }
}
