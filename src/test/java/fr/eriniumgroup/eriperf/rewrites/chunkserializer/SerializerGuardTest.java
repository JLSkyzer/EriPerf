package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

class SerializerGuardTest {
    @Test
    void ourOwnSaveListenerIsNotAModListeningButAnotherOneIs() {
        List<IEventListener> bus = new ArrayList<>(List.of(EventPriority.NORMAL));
        SerializerGuard.OwnListeners listeners =
                new SerializerGuard.OwnListeners(() -> bus.toArray(IEventListener[]::new));
        // Not two identical lambdas: they would be one object.
        IEventListener ours = new IEventListener() {
            @Override
            public void invoke(Event event) {
            }
        };
        IEventListener theirs = new IEventListener() {
            @Override
            public void invoke(Event event) {
            }
        };

        listeners.own(() -> bus.add(ours));
        assertFalse(listeners.foreign());

        bus.add(theirs);
        assertTrue(listeners.foreign());
    }

    @Test
    void aListenerThatWasThereBeforeOursIsStillAMods() {
        IEventListener theirs = event -> {
        };
        List<IEventListener> bus = new ArrayList<>(List.of(theirs));
        SerializerGuard.OwnListeners listeners =
                new SerializerGuard.OwnListeners(() -> bus.toArray(IEventListener[]::new));

        listeners.own(() -> {
        });

        assertTrue(listeners.foreign());
    }

    @Test
    void aMixinThatHooksTheSaveIsSeenUnderAnyOfItsNames() {
        assertTrue(SerializerGuard.hooksSave(mixinTargeting("save")));
        assertTrue(SerializerGuard.hooksSave(mixinTargeting("m_140258_")));
        assertTrue(SerializerGuard.hooksSave(
                mixinTargeting("Lnet/minecraft/server/level/ChunkMap;save(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z")));
        assertTrue(SerializerGuard.hooksSave(mixinTargeting("*")));
    }

    @Test
    void aMixinThatLeavesTheSaveAloneIsNot() {
        assertFalse(SerializerGuard.hooksSave(mixinTargeting("saveAllChunks(Z)V")));
        assertFalse(SerializerGuard.hooksSave(mixinTargeting("tick")));
    }

    private static ClassNode mixinTargeting(String selector) {
        AnnotationNode inject = new AnnotationNode("Lorg/spongepowered/asm/mixin/injection/Inject;");
        inject.values = List.of("method", List.of(selector));
        MethodNode handler = new MethodNode();
        handler.visibleAnnotations = List.of(inject);
        ClassNode mixin = new ClassNode();
        mixin.methods = List.of(handler);
        return mixin;
    }
}
