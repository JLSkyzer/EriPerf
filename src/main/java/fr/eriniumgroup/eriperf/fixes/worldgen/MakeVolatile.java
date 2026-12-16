/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * Makes some fields of the game's structure pieces {@code volatile}, so that a flag one thread sets ("chest placed")
 * is seen by the thread that places the next part of the same piece. A Mixin cannot change a modifier: the Mixin plugin
 * calls this just before a class that has a Mixin of the module is transformed.
 * <p>
 * Each field is listed under its official name and under the name it has in the game as it is shipped (SRG, from the
 * Forge mappings of 1.20.1): a field is matched under either name.
 */
public final class MakeVolatile {
    private static final String B = "net/minecraft/world/level/levelgen/structure/";
    private static final String S = B + "structures/";

    /** Class (internal name) to {@code official=shipped:descriptor}. */
    private static final Map<String, List<String>> FIELDS = Map.ofEntries(
            Map.entry(S + "MineshaftPieces$MineShaftCorridor", List.of("hasPlacedSpider=f_227728_:Z")),
            Map.entry(S + "NetherFortressPieces$MonsterThrone", List.of("hasPlacedSpawner=f_228354_:Z")),
            Map.entry(S + "NetherFortressPieces$CastleSmallCorridorLeftTurnPiece", List.of("isNeedingChest=f_228230_:Z")),
            Map.entry(S + "NetherFortressPieces$CastleSmallCorridorRightTurnPiece", List.of("isNeedingChest=f_228292_:Z")),
            Map.entry(S + "NetherFortressPieces$StartPiece", List.of("previousPiece=f_228507_:L" + S + "NetherFortressPieces$PieceWeight;")),
            Map.entry(S + "OceanMonumentPieces$RoomDefinition", List.of("claimed=f_228939_:Z", "isSource=f_228940_:Z", "scanIndex=f_228941_:I")),
            Map.entry(S + "OceanMonumentPieces$MonumentBuilding", List.of(
                    "sourceRoom=f_228643_:L" + S + "OceanMonumentPieces$RoomDefinition;",
                    "coreRoom=f_228644_:L" + S + "OceanMonumentPieces$RoomDefinition;")),
            // C2ME lists this one, but no Mixin of the module targets the class: it is never reached.
            Map.entry(B + "TemplateStructurePiece", List.of("templatePosition=f_73658_:Lnet/minecraft/core/BlockPos;")),
            Map.entry(S + "StrongholdPieces$ChestCorridor", List.of("hasPlacedChest=f_229463_:Z")),
            Map.entry(S + "StrongholdPieces$PortalRoom", List.of("hasPlacedSpawner=f_229627_:Z")),
            Map.entry(S + "StrongholdPieces$StartPiece", List.of(
                    "previousPiece=f_229797_:L" + S + "StrongholdPieces$PieceWeight;",
                    "portalRoomPiece=f_229798_:L" + S + "StrongholdPieces$PortalRoom;")),
            Map.entry(B + "ScatteredFeaturePiece", List.of("heightPosition=f_72790_:I")),
            Map.entry(S + "SwampHutPiece", List.of("spawnedWitch=f_229949_:Z", "spawnedCat=f_229950_:Z")),
            Map.entry(S + "WoodlandMansionPieces$PlacementData", List.of(
                    "rotation=f_230138_:Lnet/minecraft/world/level/block/Rotation;",
                    "position=f_230139_:Lnet/minecraft/core/BlockPos;",
                    "wallType=f_230140_:Ljava/lang/String;")));

    private MakeVolatile() {
    }

    public static Iterable<String> targetClasses() {
        return FIELDS.keySet();
    }

    public static List<String> fieldsOf(String internalName) {
        return FIELDS.getOrDefault(internalName, List.of());
    }

    /** @return whether a field was changed */
    public static boolean transform(ClassNode node) {
        return !makeVolatile(node).isEmpty();
    }

    /** @return the {@code Class.field} of every field made volatile, under the name it has in this class */
    public static List<String> makeVolatile(ClassNode node) {
        List<String> wanted = FIELDS.get(node.name);
        if (wanted == null) {
            return List.of();
        }
        List<String> accepted = new ArrayList<>();
        for (String entry : wanted) {
            int colon = entry.indexOf(':');
            int equals = entry.indexOf('=');
            String desc = entry.substring(colon + 1);
            accepted.add(entry.substring(0, equals) + ":" + desc);
            accepted.add(entry.substring(equals + 1, colon) + ":" + desc);
        }
        List<String> changed = new ArrayList<>();
        for (var field : node.fields) {
            if (accepted.contains(field.name + ":" + field.desc)) {
                field.access |= Opcodes.ACC_VOLATILE;
                changed.add(node.name.substring(node.name.lastIndexOf('/') + 1) + "." + field.name);
            }
        }
        return changed;
    }
}
