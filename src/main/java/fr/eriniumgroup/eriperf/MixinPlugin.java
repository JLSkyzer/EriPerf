package fr.eriniumgroup.eriperf;

import fr.eriniumgroup.eriperf.base.AppliedMixins;
import fr.eriniumgroup.eriperf.base.ModModule;
import fr.eriniumgroup.eriperf.base.Settings;
import fr.eriniumgroup.eriperf.fixes.worldgen.MakeVolatile;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Applique les Mixins des modules actifs, et aucun avec {@code -Deriperf.disabled=true} : le jeu se comporte alors
 * comme sans le mod. Sert aux mondes de référence de {@code tools/check-world.ps1}. Tout changement du jeu qui ne
 * passe pas par un Mixin doit suivre le même réglage.
 */
public final class MixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (EriPerf.disabled()) {
            return false;
        }
        Settings settings = Settings.get();
        if (!settings.enabled(ModModule.ofMixin(mixinClassName)) || !settings.mixinEnabled(mixinClassName)) {
            return false;
        }
        // Sans compteurs, le chronométrage des étapes n'a rien à alimenter.
        boolean apply = settings.counters() || !needsCounters(mixinClassName);
        if (apply) {
            AppliedMixins.INSTANCE.enabled(mixinClassName);
        }
        return apply;
    }

    /** Only the Mixin that times the generation steps; the bug fix of the same short name must not follow the counters. */
    static boolean needsCounters(String mixinClassName) {
        return mixinClassName.endsWith(".base.MixinChunkStatus");
    }

    @Override
    public void onLoad(String mixinPackage) {
        // La configuration est lue ici, avant que les classes du jeu soient transformées.
        if (!EriPerf.disabled()) {
            Settings.get();
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".fixesworldgenthreadingissues.asm.ASMTargets")) {
            AppliedMixins.INSTANCE.volatileFields(MakeVolatile.makeVolatile(targetClass));
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        AppliedMixins.INSTANCE.applied(mixinClassName);
    }
}
