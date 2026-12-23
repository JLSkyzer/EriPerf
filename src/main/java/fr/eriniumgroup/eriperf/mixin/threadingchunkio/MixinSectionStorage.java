/*
 * Ported from C2ME (c2me-threading-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.threadingchunkio;

import com.mojang.serialization.DynamicOps;
import fr.eriniumgroup.eriperf.threading.chunkio.ColumnPreload;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.SectionStorage;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Points of interest of a chunk are read with it, so filling them in does not wait on the disk on the server thread. */
@Mixin(SectionStorage.class)
public abstract class MixinSectionStorage implements ColumnPreload {
    @Unique
    private static final Logger eriperf$LOGGER = LoggerFactory.getLogger("EriPerf chunk load");

    @Shadow
    @Final
    private IOWorker worker;

    @Shadow
    @Final
    private Long2ObjectMap<Optional<?>> storage;

    @Shadow
    @Final
    private RegistryAccess registryAccess;

    @Shadow
    @Final
    protected LevelHeightAccessor levelHeightAccessor;

    @Shadow
    private <T> void readColumn(ChunkPos pos, DynamicOps<T> ops, @Nullable T data) {
        throw new AssertionError();
    }

    @Override
    public CompletableFuture<Optional<CompoundTag>> eriperf$readColumn(ChunkPos pos) {
        if (eriperf$inMemory(pos)) {
            return CompletableFuture.completedFuture(null);
        }
        return this.worker.loadAsync(pos).exceptionally(error -> null);
    }

    @Override
    public void eriperf$applyColumn(ChunkPos pos, @Nullable Optional<CompoundTag> data) {
        if (data == null || eriperf$inMemory(pos)) {
            return;
        }
        try {
            readColumn(pos, RegistryOps.create(NbtOps.INSTANCE, this.registryAccess), (Tag) data.orElse(null));
        } catch (Exception e) {
            eriperf$LOGGER.warn("Couldn't apply the data read ahead for {}; the game will read it itself", pos, e);
        }
    }

    @Unique
    private boolean eriperf$inMemory(ChunkPos pos) {
        return this.storage.containsKey(SectionPos.asLong(pos.x, this.levelHeightAccessor.getMinSection(), pos.z));
    }
}
