// Small stand-ins for the parts of Media Systems that the engine expects around it.
package net.japanesefestivals.acoustics;

import net.minecraft.client.Minecraft;

/** Runs OpenAL work on the game's own sound thread. The fields are opened by accesstransformer.cfg. */
final class SoundChannels {
    private SoundChannels() {}
    static void execute(Runnable task) {
        Minecraft.getInstance().getSoundManager().soundEngine.executor.execute(task);
    }
}
