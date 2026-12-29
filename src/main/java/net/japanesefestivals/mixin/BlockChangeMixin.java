package net.japanesefestivals.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.japanesefestivals.acoustics.SpatialAudioClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A door that opens or a wall that goes up changes the acoustics at once. */
@Mixin(LevelRenderer.class)
abstract class BlockChangeMixin {
    @Inject(method="blockChanged",at=@At("HEAD"))
    private void japanese_festivals$changed(BlockGetter level,BlockPos pos,BlockState before,BlockState after,int flags,CallbackInfo info) {
        if(before!=after) SpatialAudioClient.blockChanged(pos);
    }
}
