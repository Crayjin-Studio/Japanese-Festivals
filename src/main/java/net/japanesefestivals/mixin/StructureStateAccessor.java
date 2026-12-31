package net.japanesefestivals.mixin;

import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The placement of the venues looks for land in fitting biomes. */
@Mixin(ChunkGeneratorStructureState.class)
public interface StructureStateAccessor {
    @Accessor("biomeSource") BiomeSource japanese_festivals$biomes();
}
