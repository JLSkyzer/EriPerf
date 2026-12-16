/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;

/**
 * What {@code StrongholdPieces} keeps in static fields while it lays out one stronghold, kept per thread instead.
 * A Mixin class may not offer a public static member, so the Mixins of the module share these from here.
 */
public final class StrongholdThreadLocals {
    public static final ThreadLocal<List<StrongholdPieces.PieceWeight>> CURRENT_PIECES =
            ThreadLocal.withInitial(ArrayList::new);
    public static final ThreadLocal<Integer> TOTAL_WEIGHT = ThreadLocal.withInitial(() -> 0);
    public static final ThreadLocal<Class<? extends StrongholdPieces.StrongholdPiece>> IMPOSED_PIECE = new ThreadLocal<>();

    private StrongholdThreadLocals() {
    }
}
