package fr.eriniumgroup.eriperf.base;

import net.minecraft.client.Minecraft;

/** Only loaded on a client: a paused single player world generates nothing on its main thread. */
final class ClientPause {
    private ClientPause() {
    }

    static boolean isPaused() {
        return Minecraft.getInstance().isPaused();
    }
}
