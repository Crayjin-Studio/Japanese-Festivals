package org.haruyq.mediasystems.api.audio.client;

import net.minecraft.world.level.block.state.BlockState;

/** Signatures of Media Systems' public API, for compiling only. The mod itself supplies the real classes. */
public final class AcousticMaterials {
    public record Material(float absorbLow, float absorbMid, float absorbHigh, float transmissionDbLow,
                           float transmissionDbMid, float transmissionDbHigh, float scattering) {}
    public static Material of(BlockState state) { throw new AssertionError(); }
}
