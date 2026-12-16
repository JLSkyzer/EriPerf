/*
 * Ported from C2ME (c2me-fixes-worldgen-threading-issues), Copyright (c) 2021-2024 ishland and contributors, MIT License.
 * See licenses/C2ME-MIT.txt.
 */
package fr.eriniumgroup.eriperf.fixes.worldgen;

import com.mojang.logging.LogUtils;
import java.util.ConcurrentModificationException;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import org.slf4j.Logger;

/**
 * The world's random generator, which the game builds for one thread only. A call from another thread is a bug of
 * the caller (vanilla or another mod): it is logged with its stack, and either refused ({@code enforce}) or served by
 * a generator of that thread's own, so that the shared sequence is not corrupted.
 * C2ME also rewrites the stack trace with the names of the mods whose Mixins injected the code; that part is not ported.
 */
public final class CheckedThreadLocalRandom extends SingleThreadedRandomSource {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ThreadLocal<SingleThreadedRandomSource> FALLBACK =
            ThreadLocal.withInitial(() -> new SingleThreadedRandomSource(new java.util.Random().nextLong()));

    private final Supplier<Thread> owner;
    private final boolean enforce;

    public CheckedThreadLocalRandom(long seed, Supplier<Thread> owner, boolean enforce) {
        super(seed);
        this.owner = Objects.requireNonNull(owner);
        this.enforce = enforce;
    }

    private boolean isSafe() {
        // The superclass constructor seeds the generator before this class has an owner.
        Thread thread = this.owner != null ? this.owner.get() : null;
        if (thread != null && Thread.currentThread() != thread) {
            handleNotOwner(thread);
            return false;
        }
        return true;
    }

    private void handleNotOwner(Thread thread) {
        String message = "ThreadLocalRandom accessed from a different thread (owner: %s, current: %s)"
                .formatted(thread.getName(), Thread.currentThread().getName());
        ConcurrentModificationException exception = new ConcurrentModificationException(message);
        LOGGER.error("{}\nThis is usually a bug in another mod or in vanilla code, not in EriPerf: look at the stack "
                + "below, and report it to the mod it names.", message, exception);
        if (this.enforce) {
            throw new RuntimeException(message + "\n(You can make this a warning instead of a crash with "
                    + "fixesworldgenthreadingissues.enforceSafeWorldRandomAccess in the EriPerf config)", exception);
        }
    }

    @Override
    public void setSeed(long seed) {
        if (isSafe()) {
            super.setSeed(seed);
        } else {
            FALLBACK.get().setSeed(seed);
        }
    }

    @Override
    public int next(int bits) {
        if (isSafe()) {
            return super.next(bits);
        }
        return FALLBACK.get().next(bits);
    }
}
