package fr.eriniumgroup.eriperf.bench;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Témoin des évènements de chunk, activé par {@code bench.witness} : compte chaque évènement et ceux qui arrivent
 * hors du fil du serveur, attache une donnée à chaque chunk, en ajoute une à l'évènement de sauvegarde, et vérifie
 * à la relecture que les deux sont revenues. La ligne « witness: » est écrite à l'arrêt du serveur.
 */
final class Witness {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation ID = new ResourceLocation(BenchMod.MODID, "witness");
    private static final String DATA_KEY = ID.toString();
    private static final Capability<Data> DATA = CapabilityManager.get(new CapabilityToken<>() {
    });

    private final Map<String, LongAdder> counts = new ConcurrentHashMap<>();

    static void start() {
        Witness witness = new Witness();
        FMLJavaModLoadingContext.get().getModEventBus()
                .addListener((RegisterCapabilitiesEvent event) -> event.register(Data.class));
        MinecraftForge.EVENT_BUS.addGenericListener(LevelChunk.class, witness::attach);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, witness::dataLoad);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, witness::dataSave);
        MinecraftForge.EVENT_BUS.addListener(witness::chunkLoad);
        MinecraftForge.EVENT_BUS.addListener(witness::chunkUnload);
        MinecraftForge.EVENT_BUS.addListener(witness::stopped);
    }

    private static long marker(ChunkPos pos) {
        return pos.toLong() ^ 0x5EED5EED5EED5EEDL;
    }

    private void count(String what) {
        counts.computeIfAbsent(what, key -> new LongAdder()).increment();
    }

    /** Compte l'évènement, et à part s'il n'arrive pas sur le fil du serveur. */
    private void event(String name) {
        count(name);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && !server.isSameThread()) {
            count(name + ".offThread");
        }
    }

    private void attach(AttachCapabilitiesEvent<LevelChunk> event) {
        event("attach");
        event.addCapability(ID, new Data(marker(event.getObject().getPos())));
    }

    private void dataLoad(ChunkDataEvent.Load event) {
        event("dataLoad");
        long expected = marker(event.getChunk().getPos());
        CompoundTag data = event.getData();
        count(!data.contains(DATA_KEY) ? "dataLoad.missingData"
                : data.getLong(DATA_KEY) != expected ? "dataLoad.wrongData" : "dataLoad.dataBack");
        if (event.getChunk() instanceof LevelChunk chunk) {
            count(chunk.getCapability(DATA).map(caps -> caps.restored == expected).orElse(false)
                    ? "dataLoad.capsBack" : "dataLoad.capsNotBack");
        }
    }

    private void dataSave(ChunkDataEvent.Save event) {
        event("dataSave");
        long expected = marker(event.getChunk().getPos());
        CompoundTag data = event.getData();
        data.putLong(DATA_KEY, expected);
        if (event.getChunk() instanceof LevelChunk chunk) {
            if (data.getCompound("ForgeCaps").getCompound(DATA_KEY).getLong("v") != expected) {
                count("dataSave.capsNotWritten");
            }
            // Comme dans le jeu seul, les blocs-entités sont encore là quand l'évènement est publié.
            if (data.getList("block_entities", 10).size() != chunk.getBlockEntitiesPos().size()) {
                count("dataSave.blockEntitiesDiffer");
            }
            count("dataSave.blockEntities" + (chunk.getBlockEntitiesPos().isEmpty() ? ".none" : ".some"));
        }
    }

    private void chunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel) {
            event("chunkLoad");
        }
    }

    private void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel) {
            event("chunkUnload");
        }
    }

    private void stopped(ServerStoppedEvent event) {
        Map<String, Long> sorted = new TreeMap<>();
        counts.forEach((name, adder) -> sorted.put(name, adder.sum()));
        LOGGER.info("witness: {}", sorted);
        counts.clear();
    }

    /** La donnée attachée : écrit la marque de son chunk, et retient ce qu'on lui a relu. */
    static final class Data implements ICapabilitySerializable<CompoundTag> {
        private final long marker;
        private final LazyOptional<Data> self = LazyOptional.of(() -> this);
        long restored;

        private Data(long marker) {
            this.marker = marker;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable Direction side) {
            return DATA.orEmpty(capability, self);
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("v", marker);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag tag) {
            restored = tag.getLong("v");
        }
    }
}
