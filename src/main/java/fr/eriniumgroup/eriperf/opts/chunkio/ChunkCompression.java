/*
 * Ported from C2ME (c2me-opts-chunkio), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.opts.chunkio;

import fr.eriniumgroup.eriperf.base.ModModule;
import fr.eriniumgroup.eriperf.base.Settings;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Which compression newly saved chunks get. Chunks already saved are read whatever it is. */
public final class ChunkCompression {
    private static final Logger LOGGER = LoggerFactory.getLogger("EriPerf chunk compression");

    private ChunkCompression() {
    }

    /** @param configured -1 for the game's own, else a {@code RegionFileVersion} id; an unknown id is the game's own too */
    public static RegionFileVersion resolve(int configured) {
        if (configured == -1) {
            return RegionFileVersion.VERSION_DEFLATE;
        }
        RegionFileVersion version = RegionFileVersion.fromId(configured);
        if (version == null) {
            LOGGER.warn("Unknown compression {}, using the game's default instead", configured);
            return RegionFileVersion.VERSION_DEFLATE;
        }
        return version;
    }

    /** What the configuration asks for; the game's own while {@code opts-chunkio} is off. */
    public static RegionFileVersion current() {
        return Holder.CURRENT;
    }

    private static final class Holder {
        static final RegionFileVersion CURRENT = load();

        private static RegionFileVersion load() {
            Settings settings = Settings.get();
            return settings.enabled(ModModule.OPTS_CHUNKIO) ? resolve(settings.chunkStreamVersion())
                    : RegionFileVersion.VERSION_DEFLATE;
        }
    }
}
