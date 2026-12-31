package net.japanesefestivals.mixin;

import net.japanesefestivals.Sky;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Items in the hand, banners and shields are drawn at the very end of the solid things, after the last event before the water. */
@Mixin(value=LevelRenderer.class,priority=1500)
abstract class SolidDepthMixin {
    @Inject(method="renderLevel",at=@At(value="INVOKE_STRING",target="Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",args="ldc=translucent"))
    private void japanese_festivals$solid(CallbackInfo info) { Sky.solids(); }
}
