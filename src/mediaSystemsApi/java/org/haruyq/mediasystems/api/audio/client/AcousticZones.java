package org.haruyq.mediasystems.api.audio.client;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Signatures of Media Systems' public API, for compiling only. The mod itself supplies the real classes. */
public final class AcousticZones {
    public record RoomProfile(float rt60Low, float rt60Mid, float rt60High, float preDelayMs, float earlyLevel,
                              float lateLevel, float openSkyRatio, float meanFreePath) {}
    public static RoomProfile sample(Level level, Vec3 position) { throw new AssertionError(); }
}
