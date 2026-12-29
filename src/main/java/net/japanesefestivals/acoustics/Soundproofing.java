// Small stand-ins for the parts of Media Systems that the engine expects around it.
package net.japanesefestivals.acoustics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Keeps the soundproof blocks of Media Systems working when that mod is installed as well. */
final class Soundproofing {
    static final TagKey<Block> BLOCKS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("media_systems", "soundproof"));
    private Soundproofing() {}
    static boolean sheeted(Level level, BlockPos pos) { return false; }
}
