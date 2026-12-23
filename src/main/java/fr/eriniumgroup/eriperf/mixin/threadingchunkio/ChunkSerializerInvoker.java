package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

/** The two parts of saving that run mod code or read live data, done on the server thread before the rest. */
@Mixin(ChunkSerializer.class)
public interface ChunkSerializerInvoker {
    @Invoker("saveTicks")
    static void eriperf$saveTicks(ServerLevel level, CompoundTag into, ChunkAccess.TicksToSave ticks) {
        throw new AssertionError();
    }

    @Invoker("packStructureData")
    static CompoundTag eriperf$packStructureData(StructurePieceSerializationContext context, ChunkPos pos,
                                                 Map<Structure, StructureStart> starts,
                                                 Map<Structure, LongSet> references) {
        throw new AssertionError();
    }
}
