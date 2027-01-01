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
import java.util.UUID;
import static net.japanesefestivals.BenchMotion.ease;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import java.util.HashMap;
import java.util.Map;
import static java.lang.Math.*;
import static net.japanesefestivals.BenchWork.Stage.*;

@EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT)
public final class BenchScene implements BlockEntityRenderer<BenchWork> {
    private static final Map<UUID,BenchWork> workers=new HashMap<>();
    private static boolean pressed;
    private static final Map<Object,long[]> heard=new HashMap<>();

    /** Foley belongs to the picture: each viewer plays it on the frame where the hands touch. */
    private static void listen(Object key,BenchWork.Stage stage,long started,Vec3 at,SoundSource source) {
        var level=Minecraft.getInstance().level;
        long age=level.getGameTime()-started;
        var last=heard.get(key);
        if(last==null || last[0]!=started || last[1]!=stage.ordinal()) heard.put(key,last=new long[]{started,stage.ordinal(),-1,0});
        last[3]=level.getGameTime();
        if(age>=0 && age<=stage.ticks+4) for(var beat:BenchMotion.beats(stage))
            if(beat.tick()>last[2] && beat.tick()<=age && age-beat.tick()<4)
                level.playLocalSound(at.x,at.y,at.z,Festivals.sound(beat.cue()),source,beat.gain(),
                    beat.pitch()*(.96f+.08f*level.random.nextFloat()),false);
        last[2]=max(last[2],age);
    }
    static void listen(BenchWork work) {
        if(work.stage!=EMPTY) listen(work.getBlockPos(),work.stage,work.start,Vec3.atCenterOf(work.getBlockPos()),SoundSource.BLOCKS);
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(Festivals.WORK.get(),ctx->new BenchScene());
        e.registerBlockEntityRenderer(Festivals.STAND_ENTITY.get(),ctx->(stand,partial,pose,source,packed,overlay)->new BenchScene().stand(stand,pose));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        var mc=Minecraft.getInstance();
        if(mc.level==null) heard.clear();
        else if(!mc.isPaused()) {
            for(Player p:mc.level.players()) if(p.getOffhandItem().getItem() instanceof HandTool tool) {
                var progress=tool.read(p.getOffhandItem());
                if(progress.stage()!=EMPTY) listen(p.getUUID(),progress.stage(),progress.started(),
                    p.getEyePosition().add(p.getLookAngle().scale(.6)),SoundSource.PLAYERS);
            }
            long now=mc.level.getGameTime();
            heard.values().removeIf(v->now-v[3]>100 || now<v[3]);
        }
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
            .rotateY(yaw).rotateX(pitch).translate(mirror?.08f:-.08f,-.215f,-.83f)
            .rotateX(.48f).scale(mirror?-.05f:.05f,.05f,.05f)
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
            scene.illuminate(p.level(),p.blockPosition().above());
            scene.drawTool(item.tool,progress.design(),motion(p,progress,partial),true);
        }
        var self=mc.player;
        if(mc.getCameraEntity()==self && !e.getCamera().isDetached() && !FirstPerson.enabled() && !mc.options.hideGui && !self.isInvisible())
            ownArms(self,e.getCamera(),partial);
    }

    /** Without the body of First-person Model the arms at work are drawn on their own. */
    private static void ownArms(net.minecraft.client.player.LocalPlayer p,net.minecraft.client.Camera camera,float partial) {
        var w=active(p);
        var tool=held(p);
        if(w==null && tool==null) return;
        var source=Minecraft.getInstance().renderBuffers().bufferSource();
        int light=net.minecraft.client.renderer.LevelRenderer.getLightColor(p.level(),net.minecraft.core.BlockPos.containing(p.getEyePosition(partial)));
        if(w!=null) {
            var m=new BenchMotion(w,partial);
            var local=bench(w,camera.getPosition(),new Matrix4f());
            OwnArms.draw(p,at(local,m.left),-1,m.reach,camera,source,light);
            OwnArms.draw(p,at(local,m.right),1,m.reach,camera,source,light);
        } else {
            var m=motion(p,tool.read(p.getOffhandItem()),partial);
            var local=frame(p,tool.tool,partial);
            int side=p.getMainArm()==HumanoidArm.LEFT?-1:1;
            OwnArms.draw(p,at(local,grip(m)),-side,1,camera,source,light);
            OwnArms.draw(p,at(local,m.right),side,m.reach,camera,source,light);
        }
        source.endBatch();
    }
    private static Vec3 at(Matrix4f local,Vec3 point) {
        return new Vec3(local.transformPosition((float)point.x,(float)point.y,(float)point.z,new org.joml.Vector3f()));
    }
    /** From the space of the bench to that of the camera. */
    private static Matrix4f bench(BenchWork w,Vec3 camera,Matrix4f local) {
        Vec3 origin=Vec3.atBottomCenterOf(w.getBlockPos()).subtract(camera);
        return local.translate((float)origin.x,(float)origin.y,(float)origin.z)
            .rotateY((float)atan2(-w.right.getStepZ(),w.right.getStepX())).scale(.0625f);
    }
    /** The hand that holds the tool, just outside the rim so the near wrist leaves the work visible. */
    private static Vec3 grip(BenchMotion m) { return m.hold.lerp(m.left,m.reach).add(-3.1,-.9,.1); }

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
        if(p!=null && (hideItem(p,e.getHand()==InteractionHand.MAIN_HAND) || active(p)!=null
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
        if(player==camera.getEntity() && !camera.isDetached() && !FirstPerson.body()) return;
        if(stick) {
            boolean main=player.getUsedItemHand()==net.minecraft.world.InteractionHand.MAIN_HAND;
            boolean right=holdingSpark(player,net.minecraft.world.entity.HumanoidArm.RIGHT);
            var target=Sparkler.grip(player,main,partial).subtract(camera.getPosition());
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
            Vec3 left=grip(motion);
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
        Matrix4f local=bench(w,camera.getPosition(),new Matrix4f(pose.last().pose()).invert());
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
        illuminate(w.getLevel(),w.getBlockPos().above());
        drawTool(w.tool,w.design,new BenchMotion(w,partial),false);
    }

    private static final ResourceLocation SURFACES=ResourceLocation.fromNamespaceAndPath(Festivals.ID,"textures/workshop.png");
    // Tiles of the surface sheet, drawn by tools/workshop.py.
    private static final int CYPRESS=0,OAK=1,KRAFT=2,WASHI=3,BOARD=4,POWDER=5,GRAIN=6,CORD=7,HAIR=8,PLAIN=9,SHADOW=15;
    private static final int PALE=0xd9b07c,DARK=0x7d5535,BROWN=0xc79a66,STRIP=0xcda671,BLACK=0x38332f;
    private static final int[] PALETTE={0xfffaf1,0xff4557,0xffbd42,0xbf81ff,0xff6aba,0xff9030,
            0xd3e7ff,0x64d7ff,0x76f795,0xff6695,
            0xf5b96a,0xff6743,0xffdd80,0xa16cff,0xff55ad,0xffdbbc,0xcdeaff,0xffac24,0x78ffad,0xff9982,0xfff355,0xff8141,0x73ff92,0x62fff3,0xffce8a};
    private static final double[][] BALL=arc(1,-90,90,6),LOWER=arc(1,-90,0,8),UPPER=arc(1,0,90,8);

    private BufferBuilder mesh;
    // With a shader pack the objects are drawn like entities, so that the pack lights them. Otherwise they carry their own shading.
    private boolean lit;
    private int packed;
    private void illuminate(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos at) {
        // Miniature levels, such as the stage of a Ponder scene, are drawn outside the pack.
        lit=level==Minecraft.getInstance().level && ShaderPacks.active();
        if(lit) packed=net.minecraft.client.renderer.LevelRenderer.getLightColor(level,at);
    }
    /** The least block light, for things next to a flame. */
    private static int fired(int packed,double block) {
        return net.minecraft.client.renderer.LightTexture.pack(max(net.minecraft.client.renderer.LightTexture.block(packed),(int)clamp(block,0,15)),
            net.minecraft.client.renderer.LightTexture.sky(packed));
    }
    private void begin() {
        if(!lit) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0,SURFACES);
        }
        mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,lit?DefaultVertexFormat.NEW_ENTITY:DefaultVertexFormat.POSITION_TEX_COLOR);
    }
    private void end() {
        var built=mesh.build();
        if(built==null) return;
        if(lit) net.minecraft.client.renderer.RenderType.entityCutoutNoCull(SURFACES).draw(built);
        else BufferUploader.drawWithShader(built);
    }
    private int tile;

    private void drawTool(Tool tool,int design,BenchMotion m,boolean handheld) {
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            begin();
            switch(tool) {
                case TRAY -> pan(design,m);
                case MOLD -> { if(handheld) moldStand();mold(m); }
                case RACK -> rack(design,m);
                case WHEEL -> { if(handheld) board();wheel(design,m); }
            }
            end();
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
        }
    }

    // ---- burning sticks and ground tubes ----

    private static final int[] PAPERS={0xd8504a,0x3f6fb5,0xe0b23c,0x4f9a63,0x8a5fb0};

    @SubscribeEvent
    public static void renderSticks(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc=Minecraft.getInstance();
        float partial=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera=e.getCamera().getPosition();
        var scene=new BenchScene();
        scene.matrix=new Matrix4f().scale(.0625f);
        scene.illuminate(mc.level,mc.player.blockPosition());
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        try {
            scene.begin();
            for(Player p:mc.level.players()) {
                var type=Sparkler.lit(p);
                if(type!=null && p.position().distanceToSqr(camera)<48*48 && !p.isInvisibleTo(mc.player)) scene.stick(p,type,camera,partial);
            }
            for(var show:SparkShow.active) if(show.origin.distanceToSqr(camera)<64*64) {
                if(show.plume()) scene.tube(show,camera,show.along(1));
                if(show.volley!=null && show.aim==null) for(double rib:show.volley.ribs())
                    scene.tube(show,camera,show.axis.scale(sin(rib)).add(0,cos(rib),0));
            }
            scene.end();
        } finally { RenderSystem.enableCull(); }
        var self=mc.player;
        if(mc.getCameraEntity()==self && !e.getCamera().isDetached() && !FirstPerson.enabled() && !mc.options.hideGui
                && Sparkler.lit(self)!=null) arm(self,camera,partial);
    }

    /** The fire also lights the hand and the person who holds it. */
    public static int glow(Player p,int packed,float partial) {
        var type=Sparkler.lit(p);
        if(type==null) return packed;
        int block=net.minecraft.client.renderer.LightTexture.block(packed),sky=net.minecraft.client.renderer.LightTexture.sky(packed);
        return net.minecraft.client.renderer.LightTexture.pack(max(block,(int)(11*Sparkler.heat(type,Sparkler.age(p,partial)))),sky);
    }
    /** The bare arm that holds the stick, in place of the flat item. */
    private static void arm(net.minecraft.client.player.LocalPlayer p,Vec3 camera,float partial) {
        var mc=Minecraft.getInstance();
        boolean main=Sparkler.main(p),right=holdingSpark(p,HumanoidArm.RIGHT);
        Vec3 hand=Sparkler.grip(p,main,partial).subtract(camera),along=hand.subtract(Sparkler.elbow(p,main,partial).subtract(camera)).normalize();
        var pose=new PoseStack();
        pose.translate(hand.x,hand.y,hand.z);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0,1,0,(float)along.x,(float)along.y,(float)along.z));
        pose.scale(.42f,.42f,.42f);
        // The fist closes around the paper a little above its end.
        pose.translate(right?.375f:-.375f,-.69f,0);
        var renderer=(net.minecraft.client.renderer.entity.player.PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(p);
        var source=mc.renderBuffers().bufferSource();
        int packed=glow(p,mc.getEntityRenderDispatcher().getPackedLightCoords(p,partial),partial);
        if(right) renderer.renderRightHand(pose,source,packed,p); else renderer.renderLeftHand(pose,source,packed,p);
        source.endBatch();
    }

    private static float ambient(net.minecraft.world.level.Level level,Vec3 at) {
        return .15f+.85f*level.getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(at))/15f;
    }
    /** A round, tapering rod. Stripes wind around it when the two colours differ. */
    private void rod(Vec3 a,Vec3 b,double ra,double rb,int sides,int turn,int one,int two) {
        Vec3 along=b.subtract(a).normalize(),u=along.cross(abs(along.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize(),w=along.cross(u);
        double length=min(1,b.distanceTo(a)/6);
        for(int i=0;i<sides;i++) {
            double p=TAU*i/sides,q=TAU*(i+1)/sides;
            Vec3 m=u.scale(cos(p)).add(w.scale(sin(p))),n=u.scale(cos(q)).add(w.scale(sin(q)));
            int rgb=floorMod(i+turn,sides)*2<sides?one:two;
            vertex(a.x+m.x*ra,a.y+m.y*ra,a.z+m.z*ra,m.x,m.y,m.z,0,(double)i/sides,rgb,1);
            vertex(b.x+m.x*rb,b.y+m.y*rb,b.z+m.z*rb,m.x,m.y,m.z,length,(double)i/sides,rgb,1);
            vertex(b.x+n.x*rb,b.y+n.y*rb,b.z+n.z*rb,n.x,n.y,n.z,length,(i+1.)/sides,rgb,1);
            vertex(a.x+n.x*ra,a.y+n.y*ra,a.z+n.z*ra,n.x,n.y,n.z,0,(i+1.)/sides,rgb,1);
            // Closed end
            vertex(b.x,b.y,b.z,along.x,along.y,along.z,.5,.5,rgb,.8);vertex(b.x,b.y,b.z,along.x,along.y,along.z,.5,.5,rgb,.8);
            vertex(b.x+m.x*rb,b.y+m.y*rb,b.z+m.z*rb,along.x,along.y,along.z,.4,.4,rgb,.8);
            vertex(b.x+n.x*rb,b.y+n.y*rb,b.z+n.z*rb,along.x,along.y,along.z,.4,.6,rgb,.8);
        }
    }

    private void stick(Player p,Novelty.Type type,Vec3 camera,float partial) {
        boolean senko=type==Novelty.Type.SENKO,main=Sparkler.main(p);
        double age=Sparkler.age(p,partial),front=Sparkler.front(type,age),heat=Sparkler.heat(type,age);
        float base=ambient(p.level(),p.getEyePosition());
        int dye=PAPERS[floorMod(Sparkler.paper(p),PAPERS.length)];
        double from=senko?-.17:-.62;
        int parts=senko?46:30;
        Vec3 last=null;
        double before=0;
        int around=lit?net.minecraft.client.renderer.LevelRenderer.getLightColor(p.level(),p.blockPosition().above()):0;
        for(int i=0;i<=parts;i++) {
            double s=from+(front-from)*i/parts,left=front-s;
            Vec3 at=Sparkler.point(p,main,type,s,partial).subtract(camera).scale(16);
            double radius;
            int one,two;
            if(senko) {
                // Flat coloured tail, tightly twisted neck, then the part that wraps the powder.
                tile=WASHI;
                radius=s<0?.075+.5*-s:s<.42?.075:.075+.055*ease(min(1,(s-.42)*9));
                one=s<.42?dye:mix(0xe9dcc0,dye,.22);
                two=s<.42?mix(dye,0xfff4e0,.62):0xcdb991;
            } else if(s<.36) {
                tile=OAK;
                radius=.115;
                one=two=0xd8b581;
            } else {
                // Printed paper tube, tied at the neck.
                tile=WASHI;
                radius=.27*min(1,.55+(s-.36)*14);
                boolean band=floorMod((int)floor(s*26),4)==0;
                one=type==Novelty.Type.RAINBOW?(band?0xe9e3d4:0xc9437f):(band?0xd8b24a:0x8d2f33);
                two=type==Novelty.Type.RAINBOW?(band?0xe9e3d4:0x4a63b8):one;
            }
            // Scorched paper, then a brittle black end.
            double char0=senko?.055:.07;
            if(left<char0) {
                double f=1-left/char0;
                one=mix(mix(one,0x6b4326,min(1,f*1.7)),0x17120f,f*f);
                two=mix(mix(two,0x5a3a22,min(1,f*1.7)),0x17120f,f*f);
                if(senko) radius*=1-.42*f; else radius*=1-.10*f*(.6+.4*sin(i*2.7));
            }
            if(last!=null) {
                double shine=heat*exp(-left*(senko?6:4.5));
                light=(float)min(1.35,base+shine);
                if(lit) packed=fired(around,15*shine);
                one=mix(one,mix(one,0xffb066,.55),shine*.8);two=mix(two,mix(two,0xffb066,.55),shine*.8);
                rod(last,at,before,radius,senko?6:10,senko?i:type==Novelty.Type.RAINBOW?i/2:0,one,two);
            }
            last=at;before=radius;
        }
    }

    /** Cardboard tube of a fountain, sooty at the mouth. It stays where it stood until the fire is out. */
    private void tube(SparkShow show,Vec3 camera,Vec3 up) {
        Vec3 foot=show.origin.subtract(camera).subtract(up.scale(.08)).scale(16);
        double burn=(Sky.ticks-show.start)/20.;
        if(lit) packed=fired(net.minecraft.client.renderer.LevelRenderer.getLightColor(Minecraft.getInstance().level,
            net.minecraft.core.BlockPos.containing(show.origin)),burn>0?12:0);
        light=(float)min(1.2,ambient(Minecraft.getInstance().level,show.origin)+(burn>0?.35:0));
        double k=show.power>8?1.5:1,height=show.power>8?6.4:5;
        int body=show.type==Novelty.Type.JET?0x3f7f8d:show.type==Novelty.Type.STAR_BOUQUET?0xb84d7a:show.type==Novelty.Type.TIGER_TAIL?0x8a5a2c:0xa8352f;
        Vec3 base=foot.subtract(up.scale(show.power>8?height-1.4:0));
        tile=PLAIN;
        if(show.power<=8) rod(foot,foot.add(0,.5,0),1.9,1.9,8,0,0x2e2a28,0x2e2a28);
        tile=WASHI;
        rod(base,base.add(up.scale(height*.62)),k,k,10,0,body,body);
        rod(base.add(up.scale(height*.62)),base.add(up.scale(height*.74)),k*1.02,k*1.02,10,0,0xe2c26a,0xe2c26a);
        int soot=burn>0?0x2a221d:0xcbb58c;
        rod(base.add(up.scale(height*.74)),base.add(up.scale(height)),k,k*.97,10,0,mix(body,soot,.6),mix(body,soot,.6));
    }

    /** The tubes of a fan stand, clamped to a bar at the angles that were set. */
    private void stand(FanStand.Stand stand,PoseStack pose) {
        int[] d=stand.dials;
        matrix=new Matrix4f(pose.last().pose()).translate(.5f,0,.5f).scale(.0625f);
        light=.38f+.62f*stand.getLevel().getMaxLocalRawBrightness(stand.getBlockPos().above())/15f;
        illuminate(stand.getLevel(),stand.getBlockPos().above());
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        try {
            begin();
            Vec3 right=FanStand.right(d),front=FanStand.forward(d),centre=new Vec3(0,6,0);
            tile=OAK;
            // Turntable, two cheeks and the bars between them. They turn with the bearing.
            beam(centre.subtract(right.scale(7.4)),centre.add(right.scale(7.4)),front,6.4,1.2,1,BROWN);
            for(int s=-1;s<2;s+=2) {
                Vec3 end=right.scale(7*s);
                beam(end.add(0,6,0),end.add(0,10.4,0),front,3.4,1.1,.8,DARK);
                tile=PLAIN;
                beam(end.add(front.scale(-3)).add(0,8.6,0),end.add(front.scale(3)).add(0,8.6,0),right,.9,.9,1,BLACK);
                tile=OAK;
            }
            int n=FanStand.Dial.TUBES.of(d);
            // A mark on the front edge shows which way the stand looks.
            tile=PLAIN;
            beam(front.scale(3.3).add(0,6.7,0),front.scale(6.2).add(0,6.7,0),right,1.8,.5,.15,0xd84a34);
            double r=min(1.35,6.2/max(4,n)+.35);
            for(int i=0;i<n;i++) {
                Vec3 foot=FanStand.foot(d,i).scale(16),up=FanStand.direction(d,i),top=FanStand.mouth(d,i).scale(16);
                var type=stand.loads.isEmpty()?null:stand.loads.get(i%stand.loads.size());
                int body=type==null?0x6b655c:type==Novelty.Type.STAR_BOUQUET?0xb84d7a:type==Novelty.Type.TIGER_TAIL?0x8a5a2c:0xa8352f;
                tile=WASHI;
                rod(foot,top.subtract(up.scale(1.6)),r,r,10,0,body,body);
                rod(top.subtract(up.scale(1.6)),top.subtract(up.scale(.7)),r*1.05,r*1.05,10,0,0xe2c26a,0xe2c26a);
                rod(top.subtract(up.scale(.7)),top,r,r,10,0,mix(body,0x2a221d,.55),mix(body,0x2a221d,.55));
                // Paper lids on loaded tubes, a dark hole in empty ones.
                rod(top.add(up.scale(.02)),top.add(up.scale(.05)),r*.86,0,10,0,type==null?0x15110f:0xe9dfc8,type==null?0x15110f:0xe9dfc8);
            }
            end();
        } finally { RenderSystem.enableCull(); }
    }

    // ---- geometry ----

    private static double[][] arc(double r,double lo,double hi,int n) {
        var out=new double[n+1][];
        for(int i=0;i<=n;i++) {
            double a=toRadians(lo+(hi-lo)*i/n);
            out[i]=new double[]{r*cos(a),r*sin(a)};
        }
        return out;
    }
    private static double[][] scaled(double[][] unit,double r) {
        var out=new double[unit.length][];
        for(int i=0;i<out.length;i++) out[i]=new double[]{unit[i][0]*r,unit[i][1]*r};
        return out;
    }
    private static int mix(int a,int b,double f) {
        int out=0;
        for(int s=0;s<24;s+=8) out|=(int)round((a>>s&255)+((b>>s&255)-(a>>s&255))*clamp(f,0,1))<<s;
        return out;
    }

    /** One soft window from the upper left, plus light returned by the bench. */
    private void vertex(double x,double y,double z,double nx,double ny,double nz,double u,double v,int rgb,double shade) {
        float s=(float)((tile%4+.03+.94*clamp(u,0,1))/4),t=(float)((tile/4+.03+.94*clamp(v,0,1))/4);
        if(lit) {
            var n=matrix.transformDirection(new org.joml.Vector3f((float)nx,(float)ny,(float)nz)).normalize();
            double k=min(1,shade);
            mesh.addVertex(matrix,(float)x,(float)y,(float)z)
                .setColor((int)((rgb>>16&255)*k),(int)((rgb>>8&255)*k),(int)((rgb&255)*k),255)
                .setUv(s,t).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(packed).setNormal(n.x,n.y,n.z);
            return;
        }
        double sun=-.38*nx+.80*ny+.46*nz;
        double f=min(1.08,(.57+.45*max(0,sun)+.07*max(0,-ny))*shade)*light;
        mesh.addVertex(matrix,(float)x,(float)y,(float)z)
            .setUv(s,t)
            .setColor((int)min(255,(rgb>>16&255)*f),(int)min(255,(rgb>>8&255)*f),(int)min(255,(rgb&255)*f),255);
    }

    private void quad(Vec3 a,Vec3 b,Vec3 c,Vec3 d,double u,double v,int rgb,double shade) {
        Vec3 n=b.subtract(a).cross(d.subtract(a)).normalize();
        vertex(a.x,a.y,a.z,n.x,n.y,n.z,0,0,rgb,shade);
        vertex(b.x,b.y,b.z,n.x,n.y,n.z,u,0,rgb,shade);
        vertex(c.x,c.y,c.z,n.x,n.y,n.z,u,v,rgb,shade);
        vertex(d.x,d.y,d.z,n.x,n.y,n.z,0,v,rgb,shade);
    }

    /** Rectangular bar whose grain follows its length. Width lies across the given side axis. */
    private void beam(Vec3 from,Vec3 to,Vec3 side,double width,double depth,double taper,int rgb) {
        Vec3 along=to.subtract(from).normalize();
        Vec3 w=side.subtract(along.scale(side.dot(along))).normalize(),d=along.cross(w);
        double u=min(1,to.distanceTo(from)/9);
        var p=new Vec3[8];
        for(int i=0;i<8;i++) {
            double k=i<4?1:taper;
            int q=i&3;
            p[i]=(i<4?from:to).add(w.scale((q==1 || q==2?.5:-.5)*width*k)).add(d.scale((q>1?.5:-.5)*depth*k));
        }
        for(int q=0;q<4;q++) {
            int n=(q+1)&3;
            quad(p[n],p[n+4],p[q+4],p[q],u,min(1,(q%2==0?width:depth)/5),rgb,1);
        }
        quad(p[0],p[1],p[2],p[3],.2,.2,rgb,.9);
        quad(p[7],p[6],p[5],p[4],.2,.2,rgb,.9);
    }
    private void slab(double x,double y,double z,double width,double height,double depth,int rgb) {
        beam(new Vec3(x-width/2,y,z),new Vec3(x+width/2,y,z),new Vec3(0,0,1),depth,height,1,rgb);
    }

    /** Smooth surface of revolution about a vertical axis. Profile is {radius,height}, outside on the right. */
    private void lathe(double x,double y,double z,double[][] profile,double angle,int segments,int rgb,double repeat,double shade) {
        lathe(x,y,z,profile,angle,angle+TAU,segments,rgb,repeat,shade);
    }
    private void lathe(double x,double y,double z,double[][] profile,double from,double to,int segments,int rgb,double repeat,double shade) {
        int n=profile.length-1;
        double total=0,along=0;
        var normal=new double[n][];
        for(int i=0;i<n;i++) {
            double dr=profile[i+1][0]-profile[i][0],dh=profile[i+1][1]-profile[i][1],length=max(1e-6,hypot(dr,dh));
            normal[i]=new double[]{dh/length,-dr/length,length};
            total+=length;
        }
        for(int i=0;i<n;i++) {
            double[] low=blend(normal[i],i>0?normal[i-1]:normal[i]),high=blend(normal[i],i<n-1?normal[i+1]:normal[i]);
            double v0=along/total,v1=(along+=normal[i][2])/total;
            for(int s=0;s<segments;s++) {
                double a=from+(to-from)*s/segments,b=from+(to-from)*(s+1)/segments;
                double u0=fold(repeat*s/segments),u1=fold(repeat*(s+1)/segments);
                ring(x,y,z,profile[i],low,a,u0,v0,rgb,shade);
                ring(x,y,z,profile[i],low,b,u1,v0,rgb,shade);
                ring(x,y,z,profile[i+1],high,b,u1,v1,rgb,shade);
                ring(x,y,z,profile[i+1],high,a,u0,v1,rgb,shade);
            }
        }
    }
    private void ring(double x,double y,double z,double[] p,double[] n,double a,double u,double v,int rgb,double shade) {
        vertex(x+p[0]*cos(a),y+p[1],z+p[0]*sin(a),n[0]*cos(a),n[1],n[0]*sin(a),u,v,rgb,shade);
    }
    private static double[] blend(double[] a,double[] b) {
        if(a[0]*b[0]+a[1]*b[1]<.6) return a;
        double x=a[0]+b[0],y=a[1]+b[1],l=hypot(x,y);
        return new double[]{x/l,y/l};
    }
    private static double fold(double u) { return 1-abs(1-u%2); }

    /** Matte, slightly uneven ball: a star is a kernel coated with damp composition, not a bead. */
    private void star(double x,double y,double z,double size,int color,int seed) {
        double k=1+.09*sin(seed*2.4);
        tile=GRAIN;
        lathe(x,y,z,scaled(BALL,size*k),seed*1.7,8,mix(color,0xffffff,.05*sin(seed*5.1)+.05),2,1);
    }

    private void shadow(double x,double y,double z,double r) {
        // The soft texture needs blending, and a shader pack casts shadows of its own.
        if(lit) return;
        tile=SHADOW;
        vertex(x-r,y,z-r,0,1,0,0,0,0,1);vertex(x+r,y,z-r,0,1,0,1,0,0,1);
        vertex(x+r,y,z+r,0,1,0,1,1,0,1);vertex(x-r,y,z+r,0,1,0,0,1,0,1);
    }

    /** A loose heap with an irregular foot. */
    private void heap(double x,double y,double z,double r,double height,int color,double phase) {
        if(r<=0) return;
        tile=POWDER;
        final int rings=4,n=20;
        for(int i=0;i<rings;i++) for(int s=0;s<n;s++) {
            int[][] corner={{i,s},{i,s+1},{i+1,s+1},{i+1,s}};
            for(var c:corner) {
                double f=c[0]/(double)rings,a=TAU*c[1]/n;
                double q=r*f*(1+.09*f*(sin(3*a+phase)+.6*sin(7*a-phase*1.7)));
                double slope=height/r*sin(PI*f)*1.5,px=q*cos(a),pz=q*sin(a);
                vertex(x+px,y+height*(.5+.5*cos(PI*f)),z+pz,slope*cos(a),1,slope*sin(a),.5+px/r*.45,.5+pz/r*.45,color,.92);
            }
        }
    }

    /** Grains between a tipped vessel and the heap below. */
    private void pour(Vec3 from,double floor,double age,int color,int count) {
        tile=GRAIN;
        for(int i=0;i<count;i++) {
            double f=(age*.17+i*.618)%1,y=from.y-(from.y-floor)*f*f;
            double x=from.x+.3*sin(i*7.3)*(.4+f),z=from.z+.3*cos(i*4.9)*(.4+f);
            lathe(x,y,z,scaled(BALL,.09+.05*abs(sin(i*3.1))),i,4,color,1,1);
        }
    }

    // ---- materials ----

    private static int starColor(int design,int i) {
        int flame=switch(BenchWork.TYPES[design]) {
            case SENRIN -> PALETTE[1+i%9];
            case SATURN, NISHIKI -> i<16?0xffbe54:PALETTE[design];
            case CHANGING, PEONY -> i<16?0xff445b:0x6effa7;
            default -> PALETTE[design];
        };
        // Unlit composition is dull; charcoal and binder leave only a hint of its flame colour.
        return mix(0x4a423c,flame,.52);
    }

    /** Pressed paper hemisphere with a visible wall. */
    private void casing(double x,double y,boolean lid,double angle) {
        tile=BOARD;
        var shape=lid?UPPER:LOWER;
        lathe(x,y,0,scaled(shape,3.12),angle,24,BROWN,4,1);
        if(lid) return;
        var inner=new double[LOWER.length][];
        for(int i=0;i<inner.length;i++) {
            var p=LOWER[inner.length-1-i];
            inner[i]=new double[]{p[0]*2.86,p[1]*2.86};
        }
        lathe(x,y,0,inner,angle,24,mix(BROWN,0xffffff,.16),4,.84);
        lathe(x,y,0,new double[][]{{3.12,0},{2.86,0}},angle,24,0xe0bd8c,4,1);
    }

    // ---- star pan ----

    private void pan(int design,BenchMotion m) {
        var base=matrix;
        matrix=new Matrix4f(base).translate((float)m.pan.x,(float)m.pan.y,(float)m.pan.z)
            .rotateZ((float)m.tiltZ).rotateX((float)m.tiltX);
        tile=CYPRESS;
        lathe(0,0,0,new double[][]{{0,.25},{5.1,.25},{5.45,.45},{5.8,2.05},{5.62,2.2},{5.42,2.05},{5.12,.8},{4.8,.62},{0,.62}},0,32,PALE,8,1);
        tile=CORD;
        lathe(0,0,0,new double[][]{{5.6,.82},{5.74,.86},{5.82,1.12},{5.72,1.18}},0,32,0xb98a50,8,.9);
        lathe(0,0,0,new double[][]{{5.70,1.5},{5.82,1.54},{5.9,1.78},{5.8,1.84}},0,32,0xb98a50,8,.9);
        if(m.stage!=EMPTY) {
            double heading=3*TAU*m.t-PI/2;
            Vec3 drift=new Vec3(cos(heading),0,sin(heading)).scale(.85*m.swirl);
            int dye=mix(0xcbbfb0,PALETTE[design],.62);
            contents(design,m,drift,dye);
        }
        matrix=base;
    }

    private void contents(int design,BenchMotion m,Vec3 drift,int dye) {
        boolean first=m.stage==TINT,mixing=m.stage==MIX;
        double floor=.64;
        if(first) {
            heap(-.4,floor,.2,4.1*sqrt(m.powder*2),.95*m.powder*2,dye,1);
        } else {
            int composition=mix(dye,BLACK,.48);
            double r=mixing?4.1+.5*m.blend:1.2+3.5*sqrt(m.powder);
            heap(drift.x-.2,floor,drift.z+.1,r,(mixing?1.0-.35*m.blend:.12+.55*m.powder),
                mixing?mix(dye,composition,m.blend):composition,1+m.orbit);
            double black=mixing?(2*m.powder-1)*(1-m.blend):0;
            if(black>.02) heap(.9,floor+.55,.6,2.5*sqrt(black),.75*black,BLACK,3);
        }
        if((first && m.t<.92) || (mixing && m.t<.4)) {
            // A folded sheet of paper makes the chute.
            Vec3 v=m.tool;
            tile=WASHI;
            Vec3 lip=v.add(-1.3,-.65,-.35),end=v.add(3.2,1.15,1.6),up=new Vec3(-.25,.75,.75),down=new Vec3(-.25,.75,-.75);
            quad(lip,end,end.add(up),lip.add(up.scale(.72)),1,.5,0xf4ead6,1);
            quad(lip,end,end.add(down),lip.add(down.scale(.72)),1,.5,0xf4ead6,1.02);
            if(m.t>.12) pour(lip,floor+.6,m.age,first?dye:BLACK,26);
        } else if(mixing && m.t<1) {
            // Broad wooden rake.
            Vec3 v=m.tool,g=m.right.add(.3,.9,.6);
            tile=OAK;
            beam(v.add(0,-.7,0),v.add(.1,.2,.18),new Vec3(1,0,-.4),2.3,.24,1,PALE);
            beam(v,g.add(g.subtract(v).normalize()),new Vec3(1,0,0),.36,.36,.9,PALE);
        }
        if(first || mixing) return;

        int taken=switch(m.stage) { case SCOOP_ONE->1; case SCOOP_TWO->2; case SCOOP_THREE->3; default->0; };
        boolean lifting=taken>0 && m.t<1;
        double size=.13+.36*m.growth;
        shadow(drift.x,floor+.16,drift.z,5);
        for(int i=0;i<36;i++) {
            int group=i%3;
            boolean mine=group==taken-1;
            if(group<taken-1 || (mine && !lifting)) continue;
            double r=4.55*sqrt((i+.5)/36),a=i*2.399963+m.orbit*(1-.28*r/4.55);
            double x=r*cos(a)+drift.x,z=r*sin(a)+drift.z,far=hypot(x,z),limit=4.95-size;
            if(far>limit) { x*=limit/far;z*=limit/far; }
            double hop=m.swirl*.28*pow(max(0,sin(m.age*1.4+i*2.1)),3);
            Vec3 at=new Vec3(x,floor+.1+size+hop,z);
            if(mine) {
                int k=i/3;
                Vec3 inside=m.tool.add((k%3-1)*.82+.2*(k/9),.5+(k>=9?.62:0),(k/3%3-1)*.78);
                at=at.lerp(inside,ease((m.t-.18)/.2));
            }
            star(at.x,at.y,at.z,size,mix(BLACK,starColor(design,i%24),.3+.7*m.growth),i);
        }
        if(lifting) {
            Vec3 v=m.tool;
            tile=OAK;
            lathe(v.x,v.y,v.z,new double[][]{{0,-.16},{1.35,-.1},{1.72,.62},{1.58,.64},{1.24,.04},{0,0}},0,18,0xcf9f5e,4,1);
            beam(v.add(.3,.45,1.4),m.right.add(.1,.25,.8),new Vec3(1,0,0),.58,.34,.85,0xc08d50);
        }
    }

    // ---- paper half shell ----

    private void moldStand() {
        tile=OAK;
        lathe(0,0,0,new double[][]{{0,0},{3.3,0},{3.75,.35},{3.6,.8},{3.72,3.4},{4.2,3.8},{4.2,4.2},{3.95,4.32},{3.28,4.24}},0,28,0xb07a48,7,1);
        var hollow=new double[LOWER.length][];
        for(int i=0;i<hollow.length;i++) {
            var p=LOWER[hollow.length-1-i];
            hollow[i]=new double[]{p[0]*3.26,p[1]*3.26};
        }
        lathe(0,4.24,0,hollow,0,28,0x9a683c,7,.74);
    }

    private void mold(BenchMotion m) {
        if(m.stage==EMPTY) return;
        double form=m.stage==SHEET?0:m.form,drop=m.stage==SHEET?3.2*(1-m.during(0,.75)):0;
        // Damp paper first lies on the rim, then takes the hollow's shape without changing its size.
        final int rings=8,n=32;
        tile=form<.6?WASHI:BOARD;
        int color=mix(0xf0e2c5,BROWN,form);
        for(int i=0;i<rings;i++) for(int s=0;s<n;s++) {
            int[][] corner={{i,s},{i,s+1},{i+1,s+1},{i+1,s}};
            for(var c:corner) {
                double f=c[0]/(double)rings,a=TAU*c[1]/n,theta=f*PI/2;
                double pleat=.10*f*sin(PI*form)*sin(a*8)+.05*f*(1-form)*sin(a*3+1);
                double r=f*4.35*(1-form)+3.04*sin(theta)*form;
                double y=4.42*(1-form)+(4.25-3.04*cos(theta))*form+pleat+drop;
                double tilt=form*sin(theta)*.9;
                vertex(r*cos(a),y,r*sin(a),-tilt*cos(a),1-.55*tilt,-tilt*sin(a),.5+.48*f*cos(a),.5+.48*f*sin(a),color,1-.16*form*(1-f));
            }
        }
        if(m.stage==PRESSED && m.t<1) {
            Vec3 v=m.tool;
            tile=OAK;
            lathe(v.x,v.y,v.z,scaled(LOWER,2.84),0,24,PALE,6,1);
            lathe(v.x,v.y,v.z,new double[][]{{2.84,0},{2.84,.5},{2.6,.7},{.85,.86},{.62,1.3},{.6,2.6},{.95,3.1},{.8,3.6},{0,3.75}},0,20,PALE,5,1);
        }
    }

    // ---- packing ----

    private void rack(int design,BenchMotion m) {
        double y=4.84;
        if(m.stage==CASE) y+=4*m.cover;
        casing(0,y,false,0);
        int groups=switch(m.stage) { case FIRST->1; case SECOND->2; case PACKED->3; default->0; };
        packed(design,groups,m,y);
        if(m.stage!=PACKED || m.t>=1) return;
        Vec3 v=m.tool;
        if(m.t<.61) {
            // Bursting charge: husks coated with black powder, poured from a paper cup.
            tile=KRAFT;
            Vec3 lip=v.add(-.75,-.45,-.1);
            lathe(v.x+.3,v.y-.2,v.z+.2,new double[][]{{0,-.1},{.75,-.1},{1.15,1.5},{1.02,1.5},{.66,.05}},0,14,STRIP,3,1);
            if(m.t>.26) pour(lip,3.2+1.4*m.charge,m.age,BLACK,34);
        } else mallet(v,new Vec3(0,1,0),m.right);
    }

    private void mallet(Vec3 face,Vec3 axis,Vec3 grip) {
        tile=OAK;
        Vec3 back=face.add(axis.scale(1.9)),middle=face.add(axis.scale(.95));
        Vec3 out=grip.subtract(middle).normalize();
        beam(face,back,out,1.25,1.25,1,0xc89057);
        beam(middle,middle.add(out.scale(grip.distanceTo(middle)+1)),axis,.5,.5,.9,PALE);
    }

    /** Stars line the wall one by one; the charge then holds them there. */
    private void packed(int design,int groups,BenchMotion m,double y) {
        if(groups==0) return;
        for(int i=0;i<30;i++) {
            // Rim, middle and bottom rows, in the order the hand travels round.
            int row=i<16?0:i<26?1:2,k=row==0?i:row==1?i-16:i-26;
            double order=row==0?k:row==1?k*1.6:k*4;
            int group=(int)order/8;
            if(group>=min(groups,2)) continue;
            double a=BenchMotion.ring(order),latitude=toRadians(row==0?-9:row==1?-43:-74),r=2.4;
            Vec3 at=new Vec3(r*cos(latitude)*cos(a),y+r*sin(latitude),r*cos(latitude)*sin(a));
            if(group==groups-1 && m.t<1) {
                double drop=(m.t-.08-.1*(order%8+(row==0?0:.5)))/.09;
                if(drop<0) continue;
                Vec3 from=new Vec3(2.5*cos(a),6,2.5*sin(a));
                double f=clamp(drop,0,1);
                at=new Vec3(from.x+(at.x-from.x)*f,from.y+(at.y-from.y)*f*f,from.z+(at.z-from.z)*f);
            }
            star(at.x,at.y,at.z,.445,starColor(design,row==0?i:i-10),i);
        }
        if(groups<3) return;
        double charge=m.stage==PACKED?m.charge:1;
        for(int i=0;i<7;i++) {
            double a=i*TAU/6,r=i==6?0:.95,f=m.stage==PACKED?ease((m.t-.03-.012*i)/.12):1;
            if(f>0 && charge<.8) star(r*cos(a),y-1.75+(1-f)*3.2,r*sin(a),.42,starColor(design,16+i),i+40);
        }
        if(charge>0) {
            double level=y-2.2+2.0*charge;
            // Tapping settles the heap level with the seam.
            double loose=m.stage==PACKED?.75-.55*m.during(.62,.95):.2;
            heap(0,level-.15,0,min(2.02,1.1+1.1*charge),loose,BLACK,2);
            if(charge>.6) {
                tile=WASHI;
                lathe(0,level-.2,0,new double[][]{{1.98,0},{2.1,.42*ease((charge-.6)/.4)}},0,20,0xe9dcc2,4,.92);
            }
        }
    }

    // ---- closing and pasting ----

    private void board() {
        tile=CYPRESS;
        slab(0,.2,0,16,.4,8.4,0xc99b66);
        shadow(0,.43,0,5);
        tile=OAK;
        lathe(0,.4,0,new double[][]{{0,0},{2.9,0},{3,.3},{2.5,.75},{2.35,1.5},{2.7,2.1},{2.6,2.3},{2.05,2.2},{1.8,1.8}},0,24,DARK,6,1);
    }

    private void wheel(int design,BenchMotion m) {
        if(m.stage==EMPTY) return;
        double y=5.1+(m.stage==OPEN || m.stage==MOUNTED?4*m.cover:0),angle=m.turn;
        casing(0,y,false,angle);
        if(m.close<1) {
            packed(design,3,m,y);
            Vec3 v=m.lid();
            if(m.close<.02) shadow(v.x,.44,v.z,4.2);
            casing(v.x,v.y+(m.stage==OPEN?4*m.cover:0),true,0);
            return;
        }
        casing(0,y,true,angle);
        tile=KRAFT;
        if(m.tape>0) {
            // Tape leaves the hand at the front right while the ball turns once beneath it.
            double contact=PI*.32-PI;
            lathe(0,y,0,arc(3.16,-7,7,2),angle+contact-TAU*m.tape,angle+contact,max(1,(int)ceil(28*m.tape)),0xd8b684,6,1);
            if(m.stage==JOINED && m.t<1) {
                double a=PI*.32;
                Vec3 on=new Vec3(3.17*cos(a),y,3.17*sin(a)),end=m.right;
                beam(on,end,new Vec3(0,1,0),.76,.03,1,0xd8b684);
            }
        }
        if(m.stage==JOINED && m.t>.38 && m.t<.74) mallet(m.tool,new Vec3(.86,.45,.18).normalize(),m.right);
        strips(design,y,m);
    }

    private void strips(int design,double y,BenchMotion m) {
        double k=m.wrap*BenchMotion.STRIPS;
        int laid=(int)min(floor(k),BenchMotion.STRIPS);
        double local=k-laid;
        for(int s=0;s<BenchMotion.STRIPS && s<k;s++) {
            double stroke=s<laid?1:ease(local/.72);
            if(stroke<=.01) continue;
            double centre=PI/2-PI-TAU*s/BenchMotion.STRIPS+m.turn,half=TAU/BenchMotion.STRIPS*.64;
            // Each sheet overlaps the one before. Fresh paste darkens it until the brush has passed.
            tile=KRAFT;
            double fresh=s<laid?.3:1;
            int color=mix(s%2==0?STRIP:0xd3ae7b,0x8d6940,.34*fresh);
            lathe(0,y,0,arc(3.185+.012*s,86-168*stroke,86,(int)ceil(1+13*stroke)),centre-half,centre+half,6,color,1,1);
        }
        int left=BenchMotion.STRIPS-(int)ceil(k-.01);
        if((m.stage==PAPER || m.stage==HALF || m.stage==FINISHED) && left>0) {
            double drop=m.stage==PAPER?4*(1-m.during(0,.7)):0;
            if(drop<.1) shadow(5.4,.45,.2,3.3);
            tile=KRAFT;
            for(int i=0;i<left;i++) {
                double a=.05*sin(i*2.3);
                Vec3 c=new Vec3(5.4+.12*sin(i*4.1),.5+.07*i+drop,.2);
                Vec3 d=new Vec3(sin(a),0,cos(a)).scale(3.1);
                beam(c.subtract(d),c.add(d),new Vec3(1,0,0),1.9,.05,1,i%2==0?STRIP:0xd3ae7b);
            }
        }
        boolean brushing=(m.stage==HALF && m.t<1) || (m.stage==FINISHED && m.t<.7);
        if(brushing) brush(m.tool,m.right);
        double finish=m.finish;
        if(finish<=0) return;

        // The lifting loop is tied in at the crown. It also turns the ball fuse-down in the mortar.
        tile=CORD;
        double rise=ease(finish/.55);
        Vec3 last=null;
        for(int i=0;i<=10;i++) {
            double a=PI*i/10;
            Vec3 at=new Vec3(.82*cos(a),y+3.02+1.35*rise*sin(a),.12*cos(a));
            if(last!=null) beam(last,at,new Vec3(0,0,1),.34,.34,1,0xb58b52);
            last=at;
        }
        lathe(0,y+3.0,0,new double[][]{{1.2,0},{1.05,.3},{.6,.42},{0,.44}},0,14,0xb58b52,3,.95);
        double label=ease((finish-.5)/.35);
        if(label<=0) return;
        tile=WASHI;
        double centre=PI/2,half=.40*label;
        lathe(0,y,0,arc(3.31,-19,19,5),centre-half,centre+half,6,0xf3ead5,1,1);
        tile=PLAIN;
        // Colour of the design, then the maker's vermilion seal.
        lathe(0,y,0,arc(3.33,9,14,2),centre-half*.86,centre+half*.86,6,mix(PALETTE[design],0x8a7f72,.18),1,1);
        lathe(0,y,0,arc(3.33,-13,-4,2),centre-half*.80,centre-half*.34,3,0xb8402f,1,1);
        for(int i=0;i<3;i++)
            lathe(0,y,0,arc(3.33,4.4-i*5.4,5.4-i*5.4,1),centre-half*.10,centre+half*(i==1?.5:.7),3,0x3c3530,1,1);
    }

    /** Flat paste brush, bristles bent by the stroke. */
    private void brush(Vec3 tip,Vec3 grip) {
        Vec3 along=grip.subtract(tip).normalize(),side=new Vec3(1,0,0);
        Vec3 heel=tip.add(along.scale(1.25)),neck=heel.add(along.scale(.75));
        tile=HAIR;
        beam(neck,tip.add(0,-.1,0),side,1.9,.55,.82,0xe7d3ab);
        tile=OAK;
        beam(heel,neck.add(along.scale(.55)),side,2.05,.62,.8,PALE);
        beam(neck.add(along.scale(.5)),grip.add(along.scale(1.2)),side,.95,.42,.75,PALE);
    }
}
