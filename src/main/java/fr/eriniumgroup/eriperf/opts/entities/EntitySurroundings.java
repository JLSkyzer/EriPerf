package fr.eriniumgroup.eriperf.opts.entities;

import fr.eriniumgroup.eriperf.base.sections.FactualSection;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The blocks around an entity, through what their sections are known to hold ({@link FactualSection}). */
public final class EntitySurroundings {
    /** In blocks: a larger box is left to the game, which has its own ways to give up on it. */
    private static final int LARGEST = 64;
    /** The game's margin around the box it tests (BlockCollisions). */
    private static final double MARGIN = 1.0E-7;

    private EntitySurroundings() {
    }

    /** True when no block the entity is in can hold a fluid. False also means "not known". */
    public static boolean isDry(Entity entity) {
        // The positions of Entity.updateFluidHeightAndDoFluidPushing.
        AABB box = entity.getBoundingBox().deflate(0.001);
        int minX = Mth.floor(box.minX);
        int maxX = Mth.ceil(box.maxX) - 1;
        int minY = Mth.floor(box.minY);
        int maxY = Mth.ceil(box.maxY) - 1;
        int minZ = Mth.floor(box.minZ);
        int maxZ = Mth.ceil(box.maxZ) - 1;
        return sections(entity.level(), minX, minY, minZ, maxX, maxY, maxZ, false);
    }

    /** Every fluid in the box of the entity, read one by one: what {@link #isDry} is compared with. */
    public static boolean isDryBlockByBlock(Entity entity) {
        AABB box = entity.getBoundingBox().deflate(0.001);
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.ceil(box.maxX) - 1, Mth.ceil(box.maxY) - 1, Mth.ceil(box.maxZ) - 1)) {
            if (!entity.level().getFluidState(pos).getFluidType().isAir()) {
                return false;
            }
        }
        return true;
    }

    /**
     * {@code CollisionGetter.findSupportingBlock}, reading only the positions the box touches. The game also reads the
     * ring of positions around them, in case one holds a block larger than its position: no need when no section has any.
     *
     * @return null when it is not known: ask the game
     */
    @Nullable
    @SuppressWarnings("OptionalAssignedToNull")
    public static Optional<BlockPos> findSupportingBlock(Level level, Entity entity, AABB box) {
        int minX = Mth.floor(box.minX - MARGIN);
        int maxX = Mth.floor(box.maxX + MARGIN);
        int minY = Mth.floor(box.minY - MARGIN);
        int maxY = Mth.floor(box.maxY + MARGIN);
        int minZ = Mth.floor(box.minZ - MARGIN);
        int maxZ = Mth.floor(box.maxZ + MARGIN);
        if (!sections(level, minX - 1, minY - 1, minZ - 1, maxX + 1, maxY + 1, maxZ + 1, true)) {
            return null;
        }
        CollisionContext context = CollisionContext.of(entity);
        VoxelShape boxShape = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        LevelChunk chunk = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                int chunkX = SectionPos.blockToSectionCoord(x);
                int chunkZ = SectionPos.blockToSectionCoord(z);
                if (chunk == null || chunk.getPos().x != chunkX || chunk.getPos().z != chunkZ) {
                    chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (chunk == null) {
                        return null;
                    }
                }
                for (int y = minY; y <= maxY; y++) {
                    BlockState block = chunk.getBlockState(pos.set(x, y, z));
                    VoxelShape shape = block.getCollisionShape(level, pos, context);
                    if (shape == Shapes.block()) {
                        if (!box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)) {
                            continue;
                        }
                    } else {
                        if (shape.isEmpty()) {
                            continue;
                        }
                        if (boxShape == null) {
                            boxShape = Shapes.create(box);
                        }
                        if (!Shapes.joinIsNotEmpty(shape.move(x, y, z), boxShape, BooleanOp.AND)) {
                            continue;
                        }
                    }
                    double distance = pos.distToCenterSqr(entity.position());
                    if (distance < nearestDistance
                            || distance == nearestDistance && (nearest == null || nearest.compareTo(pos) < 0)) {
                        nearest = pos.immutable();
                        nearestDistance = distance;
                    }
                }
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** True when every section the positions touch is known, and holds none of the blocks asked about. */
    private static boolean sections(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                    boolean oversized) {
        ChunkSource chunks = level.getChunkSource();
        // A level that borrows the chunks of another one may answer with blocks of its own.
        if (chunks.getLevel() != level || (long) maxX - minX > LARGEST || (long) maxY - minY > LARGEST
                || (long) maxZ - minZ > LARGEST) {
            return false;
        }
        int lowest = Math.max(level.getSectionIndex(minY), 0);
        int highest = Math.min(level.getSectionIndex(maxY), level.getSectionsCount() - 1);
        for (int chunkX = SectionPos.blockToSectionCoord(minX); chunkX <= SectionPos.blockToSectionCoord(maxX); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(minZ); chunkZ <= SectionPos.blockToSectionCoord(maxZ); chunkZ++) {
                // Never loads, and gives nothing off the thread of the level.
                LevelChunk chunk = chunks.getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    return false;
                }
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = lowest; i <= highest; i++) {
                    FactualSection section = (FactualSection) sections[i];
                    if (oversized ? section.eriperf$mayHoldOversized() : section.eriperf$mayHoldFluid()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
