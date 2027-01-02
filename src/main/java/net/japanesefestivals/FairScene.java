package net.japanesefestivals;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** What moves in the stalls: goldfish, the scoop in the water and prizes that sway and fall. */
final class FairScene {
    private FairScene() {}
    private static final ResourceLocation PICTURE=ResourceLocation.fromNamespaceAndPath(Festivals.ID,"textures/entity/goldfish.png");
    private static final RenderType FISH=RenderType.entityCutoutNoCull(PICTURE);

    @EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    static final class Setup {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(Fair.CORK_ENTITY.get(),c->new ThrownItemRenderer<>(c,.5f,false));
            e.registerEntityRenderer(Fair.GOLDFISH_ENTITY.get(),c->new net.minecraft.client.renderer.entity.EntityRenderer<Goldfish.Fish>(c) {
                { shadowRadius=.12f; }
                @Override public ResourceLocation getTextureLocation(Goldfish.Fish g) { return PICTURE; }
                @Override public void render(Goldfish.Fish g,float yaw,float partial,PoseStack pose,MultiBufferSource source,int light) {
                    super.render(g,yaw,partial,pose,source,light);
                    pose.pushPose();
                    // On dry land they lie on their side.
                    pose.translate(0,g.isInWater()?.15:.06,0);
                    pose.scale(1.7f,1.7f,1.7f);
                    pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,g.yBodyRotO,g.yBodyRot)));
                    pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(Mth.lerp(partial,g.xRotO,g.getXRot()),-35,35)));
                    if(!g.isInWater()) pose.mulPose(Axis.ZP.rotationDegrees(90));
                    fish(new Goldfish.Swim(0,0,0,0,g.breed()),(g.tickCount+partial)*(1+5*g.getDeltaMovement().length())+g.getId()*7,pose,source,light);
                    pose.popPose();
                }
            });
            e.registerEntityRenderer(Fair.SEAT_ENTITY.get(),net.minecraft.client.renderer.entity.NoopRenderer::new);
            e.registerBlockEntityRenderer(Fair.TANK_ENTITY.get(),c->(tank,partial,pose,source,light,overlay)->tank(tank,partial,pose,source,light));
            e.registerBlockEntityRenderer(Fair.BOWL_ENTITY.get(),c->(bowl,partial,pose,source,light,overlay)->bowl(bowl,partial,pose,source,light));
            e.registerBlockEntityRenderer(Fair.SHELF_ENTITY.get(),c->(shelf,partial,pose,source,light,overlay)->shelf(shelf,partial,pose,source,light));
        }
    }
    @EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
    static final class Hands {
        // The scoop is in the water while it is used.
        @SubscribeEvent
        static void hide(RenderHandEvent e) {
            var p=Minecraft.getInstance().player;
            if(p!=null && p.isUsingItem() && p.getUsedItemHand()==e.getHand() && p.getUseItem().getItem() instanceof Goldfish.Poi) e.setCanceled(true);
        }
    }

    private static void corner(VertexConsumer out,PoseStack.Pose pose,double x,double y,double z,double u,double v,int light) {
        out.addVertex(pose,(float)x,(float)y,(float)z).setColor(-1).setUv((float)u,(float)v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,1,0);
    }
    /** Two crossed sheets, one seen from above and one from the side, each bent along the body by the beat of the tail. */
    private static void fish(Goldfish.Swim s,double time,PoseStack pose,MultiBufferSource source,int light) {
        pose.pushPose();
        pose.translate(s.x(),s.y(),s.z());
        pose.mulPose(Axis.YP.rotation((float)s.yaw()));
        float k=(float)s.breed().size*.3f;
        pose.scale(k,k,k);
        var out=source.getBuffer(FISH);
        var m=pose.last();
        double row=s.breed().ordinal()*16/64.;
        // The head leads along +z. Texture: head on the left, 24 texels long and 16 high, top view then side view.
        int parts=6;
        double px=0,pz=.5;
        for(int i=0;i<parts;i++) {
            double f=(i+1.)/parts,z=.5-f,x=.17*f*f*Math.sin(time*.55*s.breed().pace-3*f);
            double u0=i/(double)parts*24/64,u1=f*24/64;
            corner(out,m,px-.33,0,pz,u0,row,light);corner(out,m,x-.33,0,z,u1,row,light);
            corner(out,m,x+.33,0,z,u1,row+.25,light);corner(out,m,px+.33,0,pz,u0,row+.25,light);
            u0+=.375;u1+=.375;
            corner(out,m,px,.33,pz,u0,row,light);corner(out,m,x,.33,z,u1,row,light);
            corner(out,m,x,-.33,z,u1,row+.25,light);corner(out,m,px,-.33,pz,u0,row+.25,light);
            px=x;pz=z;
        }
        pose.popPose();
    }
    private static void tank(Goldfish.Water tank,float partial,PoseStack pose,MultiBufferSource source,int light) {
        var level=tank.getLevel();
        if(level==null) return;
        long now=level.getGameTime();
        double time=now%(24000*64)+partial;
        for(int i=0;i<Goldfish.FISH;i++) if(tank.here(i,now)) fish(Goldfish.swim(tank.getBlockPos(),i,now+(double)partial),time,pose,source,light);
        // The tank under a scoop draws it for everybody who watches.
        for(var p:level.players()) {
            if(!p.isUsingItem() || !(p.getUseItem().getItem() instanceof Goldfish.Poi)) continue;
            var at=Goldfish.aim(p,partial);
            if(at==null || !BlockPos.containing(at.x,at.y-.1,at.z).equals(tank.getBlockPos())) continue;
            var local=at.subtract(Vec3.atLowerCornerOf(tank.getBlockPos()));
            pose.pushPose();
            pose.translate(local.x,Goldfish.SURFACE-.06+.012*Mth.sin((p.tickCount+partial)*.3f),local.z);
            pose.mulPose(Axis.YP.rotationDegrees(-p.getViewYRot(partial)+135));
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.scale(.62f,.62f,.62f);
            // Hold the hoop, not the middle of the picture, over the fish.
            pose.translate(-.16,-.16,0);
            Minecraft.getInstance().getItemRenderer().renderStatic(p.getUseItem(),ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,source,level,0);
            pose.popPose();
        }
    }
    private static void bowl(Goldfish.Home bowl,float partial,PoseStack pose,MultiBufferSource source,int light) {
        var level=bowl.getLevel();
        if(level==null) return;
        double time=level.getGameTime()%(24000*64)+(double)partial,seed=Math.floorMod(bowl.getBlockPos().asLong()*17,628)/100.;
        for(int i=0;i<bowl.fish.size();i++) {
            // They circle the weed a third of a round apart, each at its own pace within that and at its own depth.
            double a=seed+i*Math.TAU/3+.02*time+.4*Math.sin(.011*time+2*i),r=.185+.02*Math.sin(.017*time+i);
            pose.pushPose();
            pose.translate(.5+r*Math.sin(a),.255+.035*Math.sin(.023*time+2.1*i),.5+r*Math.cos(a));
            pose.scale(.8f,.8f,.8f);
            fish(new Goldfish.Swim(0,0,0,a+Math.PI/2+.25,Goldfish.Breed.values()[bowl.fish.get(i)]),time,pose,source,light);
            pose.popPose();
        }
    }
    private static final int FALL=14;
    private static void shelf(Gallery.Prizes shelf,float partial,PoseStack pose,MultiBufferSource source,int light) {
        var level=shelf.getLevel();
        if(level==null) return;
        var items=Minecraft.getInstance().getItemRenderer();
        float yaw=180-shelf.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
        for(int i=0;i<Gallery.SLOTS;i++) {
            var stack=shelf.items.get(i);
            float drop=0;
            if(stack.isEmpty()) {
                drop=(level.getGameTime()-shelf.fell[i]+partial)/FALL;
                if(shelf.falling[i]==null || drop<0 || drop>=1) continue;
                stack=shelf.falling[i];
            }
            var foot=shelf.foot(i);
            pose.pushPose();
            pose.translate(foot.x,foot.y-drop*drop*.35,foot.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            // Leans back on its lower rear edge.
            pose.mulPose(Axis.XP.rotationDegrees(-(16*shelf.push[i]+100*drop)));
            pose.translate(0,Gallery.TALL/2,0);
            pose.scale(.4f,.4f,.4f);
            // Flat pictures show their front to the shooter.
            pose.mulPose(Axis.YP.rotationDegrees(180));
            items.renderStatic(stack,ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,source,level,i);
            pose.popPose();
        }
    }
}
