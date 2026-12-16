/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.mixin.fixesworldgenthreadingissues.asm;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Empty: a class that has a Mixin of the module goes through the plugin's {@code preApply}, which makes some of its
 * fields volatile ({@code MakeVolatile}). These are the classes that hold such fields.
 */
@Mixin(targets = {
        "net.minecraft.world.level.levelgen.structure.structures.MineshaftPieces$MineShaftCorridor",
        "net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces$MonsterThrone",
        "net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces$CastleSmallCorridorLeftTurnPiece",
        "net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces$CastleSmallCorridorRightTurnPiece",
        "net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces$StartPiece",
        "net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces$RoomDefinition",
        "net.minecraft.world.level.levelgen.structure.structures.OceanMonumentPieces$MonumentBuilding",
        "net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece",
        "net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces$ChestCorridor",
        "net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces$PortalRoom",
        "net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces$StartPiece",
        "net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece",
        "net.minecraft.world.level.levelgen.structure.structures.SwampHutPiece",
        "net.minecraft.world.level.levelgen.structure.structures.WoodlandMansionPieces$PlacementData",
})
public class ASMTargets {
}
