/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

import java.util.concurrent.atomic.AtomicReferenceArray;

/** Built here because a Mixin's field initialiser may not store into an array. */
public final class ChestFlags {
    private ChestFlags() {
    }

    /** Four flags, all false (never null: see {@code MixinDesertPyramidPiece}). */
    public static AtomicReferenceArray<Boolean> allFalse() {
        AtomicReferenceArray<Boolean> flags = new AtomicReferenceArray<>(4);
        for (int i = 0; i < 4; i++) {
            flags.set(i, Boolean.FALSE);
        }
        return flags;
    }
}
