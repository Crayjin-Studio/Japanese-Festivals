package net.japanesefestivals.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.japanesefestivals.BenchScene;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class ToolInHandMixin {
    // During the gesture the tool is a moving 3D prop, not the flat inventory sprite.
    @Inject(method="renderArmWithItem",at=@At("HEAD"),cancellable=true)
    private void japaneseFestivals$hideSprite(LivingEntity entity,ItemStack stack,ItemDisplayContext context,
            HumanoidArm arm,PoseStack pose,MultiBufferSource source,int light,CallbackInfo ci) {
        if(entity instanceof Player p && (BenchScene.holdingSpark(p,arm) || (arm==p.getMainArm() && BenchScene.working(p)))) ci.cancel();
    }
}
