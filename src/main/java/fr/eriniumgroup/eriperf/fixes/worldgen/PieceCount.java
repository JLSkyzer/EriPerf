/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

/** A piece weight whose placement counter belongs to the thread that places pieces (strongholds, nether fortresses). */
public interface PieceCount {
    ThreadLocal<Integer> eriperf$placeCountOfThread();
}
