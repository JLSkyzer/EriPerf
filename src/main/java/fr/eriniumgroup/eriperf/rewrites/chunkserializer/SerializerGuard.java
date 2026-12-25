package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.ChunkStorage;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.EventListenerHelper;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventListener;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.service.MixinService;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The writer of bytes never builds the tag the game hands to other mods, and does not run what they add around it: it
 * stands aside when another mod listens to the save, changes {@code ChunkSerializer} or {@code ChunkStorage}, or hooks
 * {@code ChunkMap.save}. A mod that patches bytecode without mixin, or the codecs the game's serializer goes through,
 * is not seen.
 */
public final class SerializerGuard {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String OURS = "fr.eriniumgroup.eriperf.";
    /** {@code ChunkMap.save(ChunkAccess)}, in development and in production. */
    private static final Set<String> SAVE = Set.of("save", "m_140258_");

    private static final OwnListeners SAVE_LISTENERS = new OwnListeners(SerializerGuard::saveListeners);

    private static String lastReason;

    private SerializerGuard() {
    }

    /** Null when the writer of bytes can be used, otherwise why not. Said once in the log each time it changes. */
    public static String reason() {
        String reason = Mixins.OTHERS.isEmpty()
                ? (aModListens() ? "a mod listens to ChunkDataEvent.Save" : null)
                : "other mods change how chunks are saved: " + String.join(", ", Mixins.OTHERS);
        if (reason != null && !reason.equals(lastReason)) {
            lastReason = reason;
            LOGGER.info("EriPerf: rewrites-chunk-serializer stands aside, {}", reason);
        }
        return reason;
    }

    /**
     * Whether another mod listens to the save or changes how chunks are saved, so that a chunk has to be written for it.
     * As {@link #reason()} without its message, which is about the writer of bytes.
     */
    public static boolean othersWatchSaves() {
        return !Mixins.OTHERS.isEmpty() || aModListens();
    }

    /** Runs a registration of EriPerf's own, whose save listeners are then not counted as another mod's. */
    public static void ownListeners(Runnable registration) {
        SAVE_LISTENERS.own(registration);
    }

    /** Read on every save: a listener can be added at any time. */
    private static boolean aModListens() {
        return Bus.ID < 0 || SAVE_LISTENERS.foreign();
    }

    private static IEventListener[] saveListeners() {
        return Bus.ID < 0 ? new IEventListener[0]
                : EventListenerHelper.getListenerList(ChunkDataEvent.Save.class).getListeners(Bus.ID);
    }

    /** Whether one of the injectors of a mixin into {@code ChunkMap} names its save method. */
    static boolean hooksSave(ClassNode mixin) {
        for (MethodNode method : mixin.methods) {
            if (method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                List<Object> values = annotation.values;
                for (int i = 0; values != null && i + 1 < values.size(); i += 2) {
                    if ("method".equals(values.get(i)) && values.get(i + 1) instanceof List<?> selectors
                            && selectors.stream().anyMatch(selector -> namesSave(String.valueOf(selector)))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Anything with a wildcard is taken as naming it. */
    private static boolean namesSave(String selector) {
        int owner = selector.startsWith("L") ? selector.indexOf(';') + 1 : 0;
        int descriptor = selector.indexOf('(', owner);
        String name = selector.substring(owner, descriptor < 0 ? selector.length() : descriptor).trim();
        return name.contains("*") || SAVE.contains(name);
    }

    /** The mixins of other mods merged into a class. */
    static List<String> foreignMixins(Class<?> target) {
        List<String> others = new ArrayList<>();
        for (Method method : target.getDeclaredMethods()) {
            MixinMerged merged = method.getAnnotation(MixinMerged.class);
            if (merged != null && !merged.mixin().startsWith(OURS) && !others.contains(merged.mixin())) {
                others.add(merged.mixin());
            }
        }
        return others;
    }

    private static final class Mixins {
        static final List<String> OTHERS = others();

        private static List<String> others() {
            try {
                List<String> others = foreignMixins(ChunkSerializer.class);
                others.addAll(foreignMixins(ChunkStorage.class));
                for (String mixin : foreignMixins(ChunkMap.class)) {
                    if (hooksSave(MixinService.getService().getBytecodeProvider().getClassNode(mixin))) {
                        others.add(mixin);
                    }
                }
                // An overwrite has no injector to read: it shows on the method itself.
                for (Method method : ChunkMap.class.getDeclaredMethods()) {
                    MixinMerged merged = method.getAnnotation(MixinMerged.class);
                    if (merged != null && SAVE.contains(method.getName()) && !merged.mixin().startsWith(OURS)) {
                        others.add(merged.mixin());
                    }
                }
                return others;
            } catch (Exception | LinkageError e) {
                LOGGER.warn("EriPerf: cannot look for other mods' mixins, rewrites-chunk-serializer stays off", e);
                return List.of("mixins that could not be checked");
            }
        }
    }

    /** The listeners of an event, told apart by whether EriPerf registered them. */
    static final class OwnListeners {
        private final Supplier<IEventListener[]> current;
        private final Set<IEventListener> own = Collections.newSetFromMap(new IdentityHashMap<>());

        OwnListeners(Supplier<IEventListener[]> current) {
            this.current = current;
        }

        synchronized void own(Runnable registration) {
            Set<IEventListener> before = Collections.newSetFromMap(new IdentityHashMap<>());
            Collections.addAll(before, this.current.get());
            registration.run();
            for (IEventListener listener : this.current.get()) {
                if (!before.contains(listener)) {
                    this.own.add(listener);
                }
            }
        }

        /** Priority markers sit in the same list and are not listeners of anybody. */
        boolean foreign() {
            for (IEventListener listener : this.current.get()) {
                if (!(listener instanceof EventPriority) && !this.own.contains(listener)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final class Bus {
        static final int ID = busOfForge();

        private static int busOfForge() {
            try {
                Field id = EventBus.class.getDeclaredField("busID");
                id.setAccessible(true);
                return id.getInt(MinecraftForge.EVENT_BUS);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOGGER.warn("EriPerf: cannot read Forge's event bus, rewrites-chunk-serializer stays off", e);
                return -1;
            }
        }
    }
}
