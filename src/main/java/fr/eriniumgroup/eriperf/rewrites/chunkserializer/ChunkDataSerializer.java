/*
 * Ported from C2ME (c2me-rewrites-chunk-serializer), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.rewrites.chunkserializer;

import com.mojang.logging.LogUtils;
import fr.eriniumgroup.eriperf.threading.chunkio.SaveSnapshot;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.BelowZeroRetrogen;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.function.Supplier;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import static fr.eriniumgroup.eriperf.rewrites.chunkserializer.NbtWriter.name;

/**
 * Forge's {@code ChunkSerializer.write}, writing bytes instead of building tags. What is rare, or what Forge and mods
 * shape themselves (blending, below-zero retrogen, upgrade data, structures, capabilities), is still built by the game
 * and copied in. To compare with {@code ChunkSerializer.write} line by line when Forge changes.
 */
public final class ChunkDataSerializer {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final byte[] DATA_VERSION = name("DataVersion");
    private static final byte[] X_POS = name("xPos");
    private static final byte[] Y_POS = name("yPos");
    private static final byte[] Z_POS = name("zPos");
    private static final byte[] LAST_UPDATE = name("LastUpdate");
    private static final byte[] INHABITED_TIME = name("InhabitedTime");
    private static final byte[] STATUS = name("Status");
    private static final byte[] BLENDING_DATA = name("blending_data");
    private static final byte[] BELOW_ZERO_RETROGEN = name("below_zero_retrogen");
    private static final byte[] UPGRADE_DATA = name("UpgradeData");
    private static final byte[] SECTIONS = name("sections");
    private static final byte[] BLOCK_STATES = name("block_states");
    private static final byte[] BIOMES = name("biomes");
    private static final byte[] PALETTE = name("palette");
    private static final byte[] DATA = name("data");
    private static final byte[] BLOCK_LIGHT = name("BlockLight");
    private static final byte[] SKY_LIGHT = name("SkyLight");
    private static final byte[] Y = name("Y");
    private static final byte[] IS_LIGHT_ON = name("isLightOn");
    private static final byte[] BLOCK_ENTITIES = name("block_entities");
    private static final byte[] ENTITIES = name("entities");
    private static final byte[] CARVING_MASKS = name("CarvingMasks");
    private static final byte[] FORGE_CAPS = name("ForgeCaps");
    private static final byte[] POST_PROCESSING = name("PostProcessing");
    private static final byte[] HEIGHTMAPS = name("Heightmaps");
    private static final byte[] STRUCTURES = name("structures");
    private static final byte[] STARTS = name("starts");
    private static final byte[] REFERENCES = name("References");

    private ChunkDataSerializer() {
    }

    /**
     * The bytes of the chunk, as {@code NbtIo} would write {@code ChunkSerializer.write}'s answer.
     *
     * @param snapshot null on the server thread; off it, what was copied there of what must not be read from here
     */
    public static byte[] write(ServerLevel level, ChunkAccess chunk, @Nullable SaveSnapshot snapshot) {
        NbtWriter writer = new NbtWriter();
        ChunkPos pos = chunk.getPos();
        writer.putInt(DATA_VERSION, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        writer.putInt(X_POS, pos.x);
        writer.putInt(Y_POS, chunk.getMinSection());
        writer.putInt(Z_POS, pos.z);
        writer.putLong(LAST_UPDATE, snapshot == null ? level.getGameTime() : snapshot.gameTime);
        writer.putLong(INHABITED_TIME, chunk.getInhabitedTime());
        writer.putString(STATUS, BuiltInRegistries.CHUNK_STATUS.getKey(chunk.getStatus()).toString());

        BlendingData blending = chunk.getBlendingData();
        if (blending != null) {
            BlendingData.CODEC.encodeStart(NbtOps.INSTANCE, blending).resultOrPartial(LOGGER::error)
                    .ifPresent(tag -> writer.putTag(BLENDING_DATA, tag));
        }
        BelowZeroRetrogen retrogen = chunk.getBelowZeroRetrogen();
        if (retrogen != null) {
            BelowZeroRetrogen.CODEC.encodeStart(NbtOps.INSTANCE, retrogen).resultOrPartial(LOGGER::error)
                    .ifPresent(tag -> writer.putTag(BELOW_ZERO_RETROGEN, tag));
        }
        UpgradeData upgrade = chunk.getUpgradeData();
        if (!upgrade.isEmpty()) {
            writer.putTag(UPGRADE_DATA, upgrade.write());
        }

        sections(writer, level, chunk, snapshot);
        if (chunk.isLightCorrect()) {
            writer.putBoolean(IS_LIGHT_ON, true);
        }
        blockEntities(writer, chunk, snapshot);
        if (chunk.getStatus().getChunkType() == ChunkStatus.ChunkType.PROTOCHUNK) {
            protoChunk(writer, (ProtoChunk) chunk);
        } else if (chunk instanceof LevelChunk levelChunk) {
            capabilities(writer, snapshot == null ? levelChunk::writeCapsToNBT : () -> snapshot.capabilities);
        }
        if (snapshot == null) {
            ticks(writer, level, chunk);
        } else {
            for (String key : snapshot.ticks.getAllKeys()) {
                writer.putTag(name(key), snapshot.ticks.get(key));
            }
        }
        postProcessing(writer, chunk.getPostProcessing());
        heightmaps(writer, chunk);
        if (snapshot == null) {
            structures(writer, level, pos, chunk.getAllStarts(), chunk.getAllReferences());
        } else {
            writer.putTag(STRUCTURES, snapshot.structures);
        }
        return writer.toByteArray();
    }

    private static void sections(NbtWriter writer, ServerLevel level, ChunkAccess chunk, @Nullable SaveSnapshot snapshot) {
        LevelChunkSection[] sections = chunk.getSections();
        LevelLightEngine light = level.getChunkSource().getLightEngine();
        LayerLightEventListener blockLight = snapshot == null
                ? light.getLayerListener(LightLayer.BLOCK) : snapshot.light(LightLayer.BLOCK);
        LayerLightEventListener skyLight = snapshot == null
                ? light.getLayerListener(LightLayer.SKY) : snapshot.light(LightLayer.SKY);
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        int list = writer.startList(SECTIONS, Tag.TAG_COMPOUND);
        int count = 0;
        for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
            int index = chunk.getSectionIndexFromSectionY(y);
            boolean inChunk = index >= 0 && index < sections.length;
            DataLayer block = blockLight.getDataLayerData(SectionPos.of(chunk.getPos(), y));
            DataLayer sky = skyLight.getDataLayerData(SectionPos.of(chunk.getPos(), y));
            boolean hasBlock = block != null && !block.isEmpty();
            boolean hasSky = sky != null && !sky.isEmpty();
            if (!inChunk && !hasBlock && !hasSky) {
                continue;
            }
            if (inChunk) {
                blockStates(writer, sections[index].getStates());
                biomes(writer, sections[index].getBiomes(), biomes);
            }
            if (hasBlock) {
                writer.putByteArray(BLOCK_LIGHT, block.getData());
            }
            if (hasSky) {
                writer.putByteArray(SKY_LIGHT, sky.getData());
            }
            writer.putByte(Y, (byte) y);
            writer.finishCompound();
            count++;
        }
        writer.finishList(list, count);
    }

    private static void blockStates(NbtWriter writer, PalettedContainer<BlockState> states) {
        PalettedContainerRO.PackedData<BlockState> packed =
                states.pack(Block.BLOCK_STATE_REGISTRY, PalettedContainer.Strategy.SECTION_STATES);
        writer.startCompound(BLOCK_STATES);
        List<BlockState> palette = packed.paletteEntries();
        writer.startFixedList(PALETTE, palette.size(), Tag.TAG_COMPOUND);
        for (BlockState state : palette) {
            writer.putTagEntry(NbtUtils.writeBlockState(state));
        }
        data(writer, packed);
        writer.finishCompound();
    }

    private static void biomes(NbtWriter writer, PalettedContainerRO<Holder<Biome>> container, Registry<Biome> registry) {
        PalettedContainerRO.PackedData<Holder<Biome>> packed =
                container.pack(registry.asHolderIdMap(), PalettedContainer.Strategy.SECTION_BIOMES);
        writer.startCompound(BIOMES);
        List<Holder<Biome>> palette = packed.paletteEntries();
        writer.startFixedList(PALETTE, palette.size(), Tag.TAG_STRING);
        for (Holder<Biome> biome : palette) {
            ResourceLocation key = biome.unwrapKey()
                    .orElseThrow(() -> new IllegalStateException("Unregistered biome " + biome)).location();
            writer.putStringEntry(name(key.toString()));
        }
        data(writer, packed);
        writer.finishCompound();
    }

    private static void data(NbtWriter writer, PalettedContainerRO.PackedData<?> packed) {
        packed.storage().map(LongStream::toArray).ifPresent(values -> writer.putLongArray(DATA, values));
    }

    private static void blockEntities(NbtWriter writer, ChunkAccess chunk, @Nullable SaveSnapshot snapshot) {
        int list = writer.startList(BLOCK_ENTITIES, Tag.TAG_COMPOUND);
        int count = 0;
        for (BlockPos pos : snapshot == null ? chunk.getBlockEntitiesPos() : snapshot.blockEntityPositions) {
            CompoundTag tag = snapshot == null ? chunk.getBlockEntityNbtForSaving(pos) : snapshot.blockEntity(pos);
            if (tag != null) {
                writer.putTagEntry(tag);
                count++;
            }
        }
        writer.finishList(list, count);
    }

    private static void protoChunk(NbtWriter writer, ProtoChunk chunk) {
        List<CompoundTag> entities = chunk.getEntities();
        writer.startFixedList(ENTITIES, entities.size(), Tag.TAG_COMPOUND);
        entities.forEach(writer::putTagEntry);
        writer.startCompound(CARVING_MASKS);
        for (GenerationStep.Carving carving : GenerationStep.Carving.values()) {
            CarvingMask mask = chunk.getCarvingMask(carving);
            if (mask != null) {
                writer.putLongArray(name(carving.toString()), mask.toArray());
            }
        }
        writer.finishCompound();
    }

    /**
     * As in the game, a provider that fails loses its own data only. Writing the tag it gave stays outside the catch: a
     * failure there leaves the chunk half written, and it must not reach the disk.
     */
    static void capabilities(NbtWriter writer, Supplier<CompoundTag> source) {
        CompoundTag capabilities = null;
        try {
            capabilities = source.get();
        } catch (Exception e) {
            LOGGER.error("A capability provider has thrown an exception trying to write state. It will not persist. Report this to the mod author", e);
        }
        if (capabilities != null) {
            writer.putTag(FORGE_CAPS, capabilities);
        }
    }

    private static void ticks(NbtWriter writer, ServerLevel level, ChunkAccess chunk) {
        long time = level.getLevelData().getGameTime();
        ChunkAccess.TicksToSave ticks = chunk.getTicksForSerialization();
        writer.putTag(name("block_ticks"), ticks.blocks().save(time, block -> BuiltInRegistries.BLOCK.getKey(block).toString()));
        writer.putTag(name("fluid_ticks"), ticks.fluids().save(time, fluid -> BuiltInRegistries.FLUID.getKey(fluid).toString()));
    }

    private static void postProcessing(NbtWriter writer, ShortList[] offsets) {
        writer.startFixedList(POST_PROCESSING, offsets.length, Tag.TAG_LIST);
        for (ShortList list : offsets) {
            if (list == null) {
                writer.startListEntry(0, Tag.TAG_SHORT);
                continue;
            }
            writer.startListEntry(list.size(), Tag.TAG_SHORT);
            for (int i = 0; i < list.size(); i++) {
                writer.putShortEntry(list.getShort(i));
            }
        }
    }

    private static void heightmaps(NbtWriter writer, ChunkAccess chunk) {
        writer.startCompound(HEIGHTMAPS);
        for (Map.Entry<Heightmap.Types, Heightmap> entry : chunk.getHeightmaps()) {
            if (chunk.getStatus().heightmapsAfter().contains(entry.getKey())) {
                writer.putLongArray(name(entry.getKey().getSerializationKey()), entry.getValue().getRawData());
            }
        }
        writer.finishCompound();
    }

    private static void structures(NbtWriter writer, ServerLevel level, ChunkPos pos,
                                   Map<Structure, StructureStart> starts, Map<Structure, LongSet> references) {
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        Registry<Structure> registry = context.registryAccess().registryOrThrow(Registries.STRUCTURE);
        writer.startCompound(STRUCTURES);
        writer.startCompound(STARTS);
        for (Map.Entry<Structure, StructureStart> entry : starts.entrySet()) {
            writer.putTag(name(registry.getKey(entry.getKey()).toString()), entry.getValue().createTag(context, pos));
        }
        writer.finishCompound();
        writer.startCompound(REFERENCES);
        for (Map.Entry<Structure, LongSet> entry : references.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                writer.putLongArray(name(registry.getKey(entry.getKey()).toString()), entry.getValue().toLongArray());
            }
        }
        writer.finishCompound();
        writer.finishCompound();
    }
}
