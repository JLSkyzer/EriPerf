package fr.eriniumgroup.eriperf.threading.worldgen;

import net.minecraft.world.level.ChunkPos;

/** What the chunk map of one level keeps for parallel generation. */
public interface WorldgenLevel {
    SchedulingManager eriperf$scheduling();

    /** For the steps that stay one at a time. */
    SerialQueue eriperf$serial();

    void eriperf$dropLightTicket(ChunkPos pos);
}
