package net.japanesefestivals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.japanesefestivals.FireworkBench.Tool;
import dev.tr7zw.firstperson.api.FirstPersonAPI;
import java.util.UUID;
import static net.japanesefestivals.BenchMotion.ease;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;
import static net.japanesefestivals.BenchWork.Stage.*;

@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public final class BenchScene implements BlockEntityRenderer<BenchWork> {
    private static final Map<UUID,BenchWork> workers=new HashMap<>();
    private static boolean pressed;

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Festivals.WORK.get(),ctx->new BenchScene());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(!mc.options.keyUse.isDown()) pressed=false;
        workers.entrySet().removeIf(entry->{
            var w=entry.getValue();
            return w.isRemoved() || w.getLevel()!=mc.level || w.stage==EMPTY || !entry.getKey().equals(w.owner)
                    || mc.level.getGameTime()-w.start>40;
        });
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        if(!e.isUseItem()) return;
        var mc=Minecraft.getInstance();
        if(mc.player!=null && mc.player.getItemInHand(e.getHand()).getItem() instanceof HandTool) {
            e.setSwingHand(false);
            if(pressed) e.setCanceled(true);
            pressed=true;
        } else if(mc.hitResult instanceof BlockHitResult hit && mc.level!=null
                && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof FireworkBench) {
            e.setSwingHand(false);
            if(pressed) e.setCanceled(true);
            pressed=true;
        }
    }

    public static boolean holdingSpark(Player p,net.minecraft.world.entity.HumanoidArm arm) {
        return p.isUsingItem() && p.getUseItem().getItem() instanceof Novelty &&
            (arm==p.getMainArm())==(p.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    private static HandTool held(Player p) {
        if(p.isSpectator() || p.isSleeping() || p.isSwimming() || p.isFallFlying() || p.isUsingItem()
                || active(p)!=null) return null;
        return p.getOffhandItem().getItem() instanceof HandTool tool ? tool:null;
    }

    public static boolean hideItem(Player p,boolean main) {
        if(active(p)!=null) return main;
        var tool=held(p);
        return tool!=null && (!main || tool.read(p.getOffhandItem()).busy(p.level().getGameTime()));
    }

    // Work and hands share one frame, even as the player turns or switches dominant hand.
    private static Matrix4f frame(Player p,Tool tool,float partial) {
        Vec3 origin=p.getEyePosition(partial).subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        boolean mirror=p.getMainArm()==HumanoidArm.LEFT;
        float yaw=(float)toRadians(180-p.getViewYRot(partial));
        float pitch=(float)toRadians(-clamp(p.getViewXRot(partial),-50,55));
        return new Matrix4f().translation((float)origin.x,(float)origin.y,(float)origin.z)
            .rotateY(yaw).rotateX(pitch).translate(mirror?.08f:-.08f,-.206f,-.76f)
            .rotateX(.48f).scale(mirror?-.043f:.043f,.043f,.043f)
            .translate(0,tool==Tool.TRAY?-1:tool==Tool.MOLD?-3:-4,0);
    }

    private static BenchMotion motion(Player p,HandTool.Progress progress,float partial) {
        return new BenchMotion(progress.stage(),p.level().getGameTime()-progress.started()+partial);
    }

    @SubscribeEvent
    public static void renderTools(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc=Minecraft.getInstance();
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        for(Player p:mc.level.players()) {
            HandTool item=held(p);
            if(item==null || p.distanceToSqr(e.getCamera().getPosition())>48*48 || p.isInvisibleTo(mc.player)) continue;
            var progress=item.read(p.getOffhandItem());
            var scene=new BenchScene();
            scene.matrix=frame(p,item.tool,partial);
            scene.light=.65f+.35f*p.level().getMaxLocalRawBrightness(p.blockPosition())/15f;
            scene.drawTool(item.tool,progress.design(),motion(p,progress,partial),true);
        }
    }

    private static BenchWork active(Player player) {
        BenchWork w=workers.get(player.getUUID());
        if(w==null || w.stage==EMPTY || w.isRemoved() || w.getLevel()!=player.level()
                || !player.getUUID().equals(w.owner) || player.isSpectator() || player.isPassenger()
                || player.isSleeping() || player.isSwimming() || player.isFallFlying()) return null;
        Vec3 d=player.position().subtract(w.getBlockPos().getCenter());
        if(d.horizontalDistanceSqr()>2.25 || abs(d.y+1.5)>1.05 || player.level().getGameTime()-w.start>w.stage.ticks+4)
            return null;
        return w;
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        var p=Minecraft.getInstance().player;
        if(p!=null && (hideItem(p,e.getHand()==InteractionHand.MAIN_HAND) || (FirstPersonAPI.isEnabled() && active(p)!=null)
            || (p.isUsingItem() && p.getUseItem().getItem() instanceof Novelty && e.getHand()==p.getUsedItemHand())))
            e.setCanceled(true);
    }

    public static void poseArms(Player player,PlayerModel<?> model,
                                PoseStack pose,float partial) {
        BenchWork w=active(player);
        boolean stick=player.isUsingItem() && player.getUseItem().getItem() instanceof Novelty;
        HandTool tool=held(player);
        if(w==null && !stick && tool==null) return;
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        if(player==camera.getEntity() && !camera.isDetached() && !FirstPersonAPI.isRenderingPlayer()) return;
        if(stick) {
            boolean main=player.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND;
            boolean right=holdingSpark(player,net.minecraft.world.entity.HumanoidArm.RIGHT);
            var target=SparkShow.grip(player,main,partial).subtract(camera.getPosition());
            var matrix=new Matrix4f(pose.last().pose()).invert().translate((float)target.x,(float)target.y,(float)target.z);
            if(right) aim(model.rightArm,model.rightSleeve,matrix,Vec3.ZERO,1,-1);
            else aim(model.leftArm,model.leftSleeve,matrix,Vec3.ZERO,1,1);
            return;
        }
        if(tool!=null) {
            var progress=tool.read(player.getOffhandItem());
            var motion=motion(player,progress,partial);
            var local=new Matrix4f(pose.last().pose()).invert().mul(frame(player,tool.tool,partial));
            boolean mirror=player.getMainArm()==HumanoidArm.LEFT;
            Vec3 grip=switch(tool.tool) {
                case TRAY -> new Vec3(-5.5+motion.shake,1.3+motion.lift,motion.slide+2);
                case MOLD -> new Vec3(-3.9,2.4,1.5);
                default -> new Vec3(-3.3,2.2,1.5);
            };
            Vec3 left=tool.tool==Tool.MOLD?grip:grip.lerp(motion.left,motion.reach);
            // Place the grip just outside the rim so the near wrist leaves the work visible.
            left=left.add(-1.8,-.45,-.65);
            if(mirror) {
                aim(model.rightArm,model.rightSleeve,local,left,1,-1);
                aim(model.leftArm,model.leftSleeve,local,motion.right,(float)motion.reach,1);
            } else {
                aim(model.leftArm,model.leftSleeve,local,left,1,1);
                aim(model.rightArm,model.rightSleeve,local,motion.right,(float)motion.reach,-1);
            }
            return;
        }
        BenchMotion m=new BenchMotion(w,partial);
        // Invert the live render transform so FPM's body offset, crouching and yaw are included.
        Matrix4f local=new Matrix4f(pose.last().pose()).invert();
        Vec3 origin=Vec3.atBottomCenterOf(w.getBlockPos()).subtract(camera.getPosition());
        local.translate((float)origin.x,(float)origin.y,(float)origin.z)
             .rotateY((float)atan2(-w.right.getStepZ(),w.right.getStepX())).scale(.0625f);
        aim(model.leftArm,model.leftSleeve,local,m.left,(float)m.reach,1);
        aim(model.rightArm,model.rightSleeve,local,m.right,(float)m.reach,-1);
    }

    private static void aim(ModelPart arm,ModelPart sleeve,
                            Matrix4f local,Vec3 point,float reach,int side) {
        if(reach<=0) return;
        var target=local.transformPosition((float)point.x,(float)point.y,(float)point.z,new org.joml.Vector3f()).mul(16);
        float x=side*5, y=2;
        target.sub(x,y,0);
        float lead=clamp(target.length()-9,0,1.35f)*reach;
        var offset=new org.joml.Vector3f(target).mul(lead/max(.001f,target.length()));
        target.sub(offset);
        arm.x=x+offset.x;
        arm.y=y+offset.y;
        arm.z=offset.z;
        arm.visible=true;
        arm.yScale=1+(clamp(target.length()/10,1,1.42f)-1)*reach;
        arm.xRot+=(-atan2(hypot(target.x,target.z),target.y)-arm.xRot)*reach;
        arm.yRot+=(atan2(-target.x,-target.z)-arm.yRot)*reach;
        arm.zRot*=1-reach;
        sleeve.copyFrom(arm);
    }

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post e) {
        if(held(e.getEntity())==null && active(e.getEntity())==null && !(e.getEntity().getUseItem().getItem() instanceof Novelty)) return;
        var model=e.getRenderer().getModel();
        model.leftArm.yScale=model.rightArm.yScale=model.leftSleeve.yScale=model.rightSleeve.yScale=1;
    }

    private Matrix4f matrix;
    private float light;
    @Override public void render(BenchWork w,float partial,PoseStack pose,MultiBufferSource source,int packed,int overlay) {
        if(w.tool!=Tool.RACK || w.stage==EMPTY) return;
        BenchWork previous=workers.get(w.owner);
        if(w.stage!=EMPTY && w.getLevel().getGameTime()-w.start<40 && (previous==null || previous.start<=w.start))
            workers.put(w.owner,w);
        matrix=new Matrix4f(pose.last().pose()).translate(.5f,0,.5f)
                .rotateY((float)atan2(-w.right.getStepZ(),w.right.getStepX())).scale(.0625f);
        light=.38f+.62f*w.getLevel().getMaxLocalRawBrightness(w.getBlockPos().above())/15f;
        drawTool(w.tool,w.design,new BenchMotion(w,partial),false);
    }

    private void drawTool(Tool tool,int design,BenchMotion m,boolean handheld) {
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            if(handheld && tool!=Tool.TRAY) {
                int rim=tool==Tool.MOLD?0xb06646:0xb77740;
                double height=tool==Tool.MOLD?3.9:2;
                for(int i=0;i<20;i++) {
                    double a=i*TAU/20;
                    double x=3.55*cos(a),z=3.55*sin(a);
                    box(x,height*.5,z,1.18,height,1.18,rim);
                    box(x,height,z,1.23,.32,1.23,LIP);
                    box(x,.36,z,1.26,.52,1.26,DARK);
                }
                box(0,.4,0,6,.68,6,DARK);
            }
            if(m.stage!=EMPTY || tool==Tool.TRAY) animate(tool,design,m);
            BufferUploader.drawWithShader(mesh.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
        }
    }

    private BufferBuilder mesh;
    private static final int WOOD=0xb56939, DARK=0x613126, LIP=0xffbf6c;
    private static final int[] PALETTE={0xfffaf1,0xff4557,0xffbd42,0xbf81ff,0xff6aba,0xff9030,
            0xd3e7ff,0x64d7ff,0x76f795,0xff6695,
            0xf5b96a,0xff6743,0xffdd80,0xa16cff,0xff55ad,0xffdbbc,0xcdeaff,0xffac24,0x78ffad,0xff9982,0xfff355,0xff8141,0x73ff92,0x62fff3};

    private void vertex(double x,double y,double z,int rgb,float shade) {
        float f=shade*light;
        mesh.addVertex(matrix,(float)x,(float)y,(float)z)
                .setColor((int)((rgb>>16&255)*f),(int)((rgb>>8&255)*f),(int)((rgb&255)*f),255);
    }

    private void box(double x,double y,double z,double width,double height,double depth,int rgb) {
        double l=x-width/2,r=x+width/2,b=y-height/2,t=y+height/2,f=z+depth/2,n=z-depth/2;
        for(int i=0;i<2;i++) {
            double v=i==0?l:r;
            float s=i==0?.88f:.62f;
            vertex(v,b,f,rgb,s);vertex(v,t,f,rgb,s);vertex(v,t,n,rgb,s);vertex(v,b,n,rgb,s);
            v=i==0?b:t; s=i==0?.46f:1;
            vertex(l,v,n,rgb,s);vertex(r,v,n,rgb,s);vertex(r,v,f,rgb,s);vertex(l,v,f,rgb,s);
            v=i==0?n:f; s=i==0?.55f:.81f;
            vertex(l,b,v,rgb,s);vertex(r,b,v,rgb,s);vertex(r,t,v,rgb,s);vertex(l,t,v,rgb,s);
        }
    }

    // Bands of latitude, with independent inner and outer faces on open hemispheres.
    private void band(double x,double y,double z,double r,double lo,double hi,
                      double angle,int segments,int color,boolean inside) {
        double r0=r*cos(lo),r1=r*cos(hi),y0=y+r*sin(lo),y1=y+r*sin(hi);
        for(int i=0;i<segments;i++) {
            double a=angle+TAU*i/segments,b=angle+TAU*(i+1)/segments;
            double mid=(hi+lo)/2;
            double diffuse=.78*sin(mid)+cos(mid)*(.36*sin((a+b)/2)-.48*cos((a+b)/2));
            float s=(float)clamp(.68+.35*(inside?-diffuse:diffuse),.34,1);
            vertex(x+r0*cos(a),y0,z+r0*sin(a),color,s);
            vertex(x+r0*cos(b),y0,z+r0*sin(b),color,s);
            vertex(x+r1*cos(b),y1,z+r1*sin(b),color,s);
            vertex(x+r1*cos(a),y1,z+r1*sin(a),color,s);
        }
    }

    private void bead(double x,double y,double z,double size,int color) {
        for(int i=-2;i<2;i++) band(x,y,z,size,i*PI/4,(i+1)*PI/4,0,7,color,false);
        box(x-size*.34,y+size*.74,z+size*.44,size*.38,size*.28,size*.36,0xfff1c6);
    }

    private void bowl(double x,double y,boolean lid,double angle) {
        for(int i=0;i<6;i++) {
            double lo=(lid?i:-i-1)*PI/12,hi=lo+PI/12;
            band(x,y,0,3.12,lo,hi,angle,24,0xd68d4f,false);
            if(!lid) band(x,y,0,2.89,lo,hi,angle,24,0xffdd9c,true);
        }
        if(!lid) for(int i=0;i<24;i++) {
            double a=i*TAU/24+angle,b=a+TAU/24;
            vertex(x+3.12*cos(a),y,3.12*sin(a),LIP,1);
            vertex(x+3.12*cos(b),y,3.12*sin(b),LIP,1);
            vertex(x+2.89*cos(b),y,2.89*sin(b),LIP,1);
            vertex(x+2.89*cos(a),y,2.89*sin(a),LIP,1);
        }
    }

    private static int starColor(int design,int i) {
        return switch(BenchWork.TYPES[design]) {
            case SENRIN -> PALETTE[1+i%9];
            case SATURN, NISHIKI -> i<16?0xffbe54:PALETTE[design];
            case CHANGING, PEONY -> i<16?0xff445b:0x6effa7;
            default -> PALETTE[design];
        };
    }

    private void animate(Tool tool,int design,BenchMotion m) {
        switch(tool) {
            case TRAY -> tray(design,m);
            case MOLD -> {
                if(m.stage==SHEET) box(0,4.24,0,8,.12,8,0xffefcc);
                else {
                    bowl(0,4.25,false,0);
                    if(m.t<1) {
                        double y=7.2-3.45*m.press;
                        box(0,y,0,6,.72,6,WOOD);
                        box(0,y+.85,0,4,1,1.2,DARK);
                    }
                }
            }
            case RACK -> {
                bowl(0,4.84,false,0);
                int groups=switch(m.stage) { case FIRST->1; case SECOND->2; case PACKED->3; default->0; };
                fill(design,groups,m.t);
            }
            case WHEEL -> turn(design,m);
        }
    }

    private void tray(int design,BenchMotion m) {
        double x=m.shake,z=m.slide,y=m.lift+.9;
        box(x,y,z,11.5,.62,10,DARK);
        box(x,y+.32,z,11,.1,9.5,0x9e5931);
        for(int sign:new int[]{-1,1}) {
            box(x+sign*5.5,y+.65,z,.5,1.14,10,WOOD);
            box(x,y+.65,z+sign*4.75,10.55,1.14,.5,LIP);
        }
        if(m.stage==EMPTY) return;
        int taken=switch(m.stage) { case SCOOP_ONE->1; case SCOOP_TWO->2; case SCOOP_THREE->3; default->0; };
        double growth=switch(m.stage) { case TINT,MIX->0; case ROLLED->m.t/2; case READY->.5+m.t/2; default->1; };
        boolean scooping=taken>0 && m.t<1;
        if(scooping) {
            Vec3 v=m.scoop;
            box(v.x,v.y,v.z,4.4,.24,2.55,LIP);
            box(v.x,v.y+.24,v.z+1.15,4.4,.46,.25,WOOD);
            box(v.x,v.y+.32,v.z+2.6,.62,.54,3.1,DARK);
        }
        for(int i=0;i<24;i++) {
            int group=i/8;
            if(group<taken-1 || (group<taken && !scooping)) continue;
            double size=.24+.29*growth;
            Vec3 pt=new Vec3(x*.67+(i%4-1.5)*2.28,y+.4+size,z+(i/4-2.5)*1.42+.15*x*cos(i));
            if(group<taken) pt=pt.lerp(m.scoop.add(i%4-1.5,.13+size,i/4%2-.5),ease(m.t/.46));
            bead(pt.x,pt.y,pt.z,size,m.stage==TINT?PALETTE[design]:starColor(design,i));
        }
    }

    private void fill(int design,int groups,double t) {
        for(int i=0;i<groups*8;i++) {
            double a=(i%16)*TAU/(i<16?16:8),r=i<16?2.34:1.34;
            Vec3 target=new Vec3(r*cos(a),i<16?4.66:3.03,r*sin(a));
            Vec3 from=new Vec3(2.8+(i%4-1.5)*.65,7.1,i/4%2-.5);
            Vec3 v=i/8==groups-1?from.lerp(target,ease((t-.04*(i%8))/.66)):target;
            bead(v.x,v.y,v.z,.43,starColor(design,i));
        }
    }

    private void turn(int design,BenchMotion m) {
        double y=5.1,angle=m.wrap*TAU*1.5;
        bowl(0,y,false,angle);
        if(m.close<1) {
            fill(design,3,1);
            bowl(-5*(1-m.close),2.1+3*m.close+3.5*sin(m.close*PI),true,0);
            return;
        }
        bowl(0,y,true,angle);
        if(m.stage==PAPER || m.stage==HALF) box(4.5,2.16,0,2.38,.18,6,0xffefd4);
        for(int i=0;i<12;i++) {
            double lo=(i-6)*PI/12,f=ease(m.wrap*12-i);
            if(f==0) continue;
            int paper=i==5||i==6?PALETTE[design]:i%2==0?0xffd597:0xf1b975;
            band(0,y,0,3.17,lo,lo+f*PI/12,angle,24,paper,false);
        }
        if((m.stage==HALF || m.stage==FINISHED) && m.t<1) {
            Vec3 v=m.right;
            box(v.x-1.38,v.y-.16,1.32,1.35,.57,1.74,0xffedc5);
            box(v.x+.95,v.y,1.6,4.14,.48,1.28,WOOD);
        }
        double finish=ease((m.wrap-.90)/.10);
        if(finish>0) {
            box(0,y+3.16,0,1.25,.46*finish,1.25,DARK);
            for(int i=0;i<7;i++) box(.025*i*i,y+3.31+.19*i*finish,0,.34,.27,.29,0x78441f);
            box(0,y,3.18,1.44,1.54*finish,.12,0xb73429);
            box(0,y,3.26,.74,.72*finish,.1,0xffce64);
        }
    }
}
