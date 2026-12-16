/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.random;

import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.fixes.worldgen.CheckedThreadLocalRandom;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.RandomSupport;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The server world's own random generator checks which thread uses it. A client world keeps the game's generator: its
 * generator is not shared with worker threads, and other mods draw from it on the client freely.
 */
@Mixin(Level.class)
public abstract class MixinLevel {
    @Shadow
    @Final
    private Thread thread;

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;"))
    private RandomSource eriperf$checkedRandom() {
        if (!((Object) this instanceof ServerLevel)) {
            return RandomSource.create();
        }
        return new CheckedThreadLocalRandom(RandomSupport.generateUniqueSeed(), () -> this.thread,
                Settings.get().enforceSafeWorldRandomAccess());
    }
}
