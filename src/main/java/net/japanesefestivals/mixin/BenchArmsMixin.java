package net.japanesefestivals.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.japanesefestivals.BenchScene;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=LivingEntityRenderer.class, priority=800)
abstract class BenchArmsMixin {
    // Apply after vanilla and animation mods have posed the actual skinned model.
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;"))
    private void japaneseFestivals$work(LivingEntity entity,float yaw,float partial,PoseStack pose,
            MultiBufferSource buffers,int light,CallbackInfo ci) {
        if(entity instanceof Player p && ((LivingEntityRenderer<?,?>)(Object)this).getModel() instanceof PlayerModel<?> model)
            BenchScene.poseArms(p,model,pose,partial);
    }

    @ModifyVariable(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at=@At("HEAD"),argsOnly=true)
    private int japaneseFestivals$glow(int light,LivingEntity entity,float yaw,float partial) {
        return entity instanceof Player p ? BenchScene.glow(p,light,partial):light;
    }
}
