// Small stand-ins for the parts of Media Systems that the engine expects around it.
package net.japanesefestivals.acoustics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The soundproof blocks, foam panels and insulation sheets of Media Systems, when that mod is installed as well. */
final class Soundproofing {
    static final TagKey<Block> BLOCKS = TagKey.create(Registries.BLOCK, id("soundproof"));
    private static final Block PANEL = BuiltInRegistries.BLOCK.get(id("acoustic_panel"));

    private Soundproofing() {}
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("media_systems", path); }
    /** An unknown block reads as air, which is no panel. */
    static boolean panel(BlockState state) { return PANEL != Blocks.AIR && state.is(PANEL); }
    static boolean sheeted(Level level, BlockPos pos) { return MediaSystems.sheeted(level, pos); }
}
