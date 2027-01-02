package net.japanesefestivals;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** How the guests of a festival look and move. Clothes, hair and faces share one picture, so a crowd goes to the screen in one piece. */
final class GuestScene extends EntityRenderer<Guest> {
    private static final ResourceLocation PICTURE=ResourceLocation.fromNamespaceAndPath(Festivals.ID,"textures/entity/guests.png");
    private static final RenderType LOOK=RenderType.entityCutoutNoCull(PICTURE);
    /** As in tools/guests.py. */
    private static final int ACROSS=8,DOWN=4,BOWS=8,OUTFITS=18,BUNS=6,HEADS=14,STRAW=11;
    private static final List<Integer> BUN=List.of(0,1,3,4,5),MASK=List.of(3,12,13);

    @EventBusSubscriber(modid=Festivals.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    static final class Setup {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers e) { e.registerEntityRenderer(Fair.GUEST_ENTITY.get(),GuestScene::new);Guest.live=GuestScene::live; }
    }

    // ---- what they do ----

    /** The flower that everybody looks at. */
    private static Vec3 focus;
    private static double grandeur;
    private static long looked=-1;
    private static void watch() {
        if(looked==Sky.ticks) return;
        looked=Sky.ticks;
        focus=null;
        double best=0;
        for(var b:Sky.shells) {
            long age=Sky.ticks-b.start-b.caliber.riseTicks;
            if(age<-30 || age>70) continue;
            double value=b.caliber.scale*(age<0?.4:1-age/110.);
            if(value>best) { best=value;focus=b.center;grandeur=age<0?0:b.caliber.scale; }
        }
    }
    private static void live(Guest g) {
        watch();
        g.strideOld=g.stride;g.paceOld=g.pace;g.bodyOld=g.body;g.headYawOld=g.headYaw;g.pitchOld=g.pitch;g.excitedOld=g.excited;g.asideOld=g.aside;
        var way=g.way();
        double dx=g.getX()-g.xo,dz=g.getZ()-g.zo,step=Math.hypot(dx,dz);
        long time=g.level().getGameTime();
        g.stride+=(float)step;
        g.pace+=(Mth.clamp((float)step/.06f,0,1)-g.pace)*.3f;
        float face=way==Guest.Way.WALK || way==Guest.Way.DANCE?g.body:g.face();
        if(way==Guest.Way.DANCE) { var middle=net.minecraft.core.BlockPos.of(g.ring()).getBottomCenter();face=(float)Math.toDegrees(Math.atan2(middle.z-g.getZ(),middle.x-g.getX()))-90+78; }
        else if(way==Guest.Way.WALK) {
            if(step>.02) face=(float)Math.toDegrees(Math.atan2(dz,dx))-90;
            // Standing still they turn to one side of the street.
            else if(g.pace<.1f) face=g.rest(face);
        }
        g.body=g.bodyOld+Mth.clamp(Mth.wrapDegrees(face-g.bodyOld)*.25f,-14,14);
        // Eyes: the sky first, then whoever comes close, then this and that
        float yaw=g.body+34*(float)Math.sin(time*.013+g.trait(6)*40)*(float)Math.sin(time*.0071+g.trait(7)*40),pitch=way==Guest.Way.STAND?16:way==Guest.Way.WALK?4:-6;
        var eye=g.getEyePosition();
        boolean seated=way==Guest.Way.BENCH || way==Guest.Way.FLOOR;
        Vec3 at=null;
        var who=Minecraft.getInstance().player;
        if(focus!=null && way!=Guest.Way.DANCE && (seated || g.trait(8)<.75f) && focus.distanceToSqr(eye)<900*900) at=focus;
        else if(who!=null && !who.isSpectator() && who.distanceToSqr(g)<9 && g.trait(9)<.6f) at=who.getEyePosition();
        if(at!=null) {
            var to=at.subtract(eye);
            yaw=(float)Math.toDegrees(Math.atan2(to.z,to.x))-90;
            pitch=-(float)Math.toDegrees(Math.atan2(to.y,Math.hypot(to.x,to.z)));
            // A stroller who is carried away by the view turns as a whole.
            if(way==Guest.Way.STAND && at==focus) g.body=g.bodyOld+Mth.clamp(Mth.wrapDegrees(yaw-g.bodyOld)*.12f,-8,8);
        }
        yaw=g.body+Mth.clamp(Mth.wrapDegrees(yaw-g.body),-75,75);
        g.headYaw=g.headYawOld+Mth.wrapDegrees(yaw-g.headYawOld)*.16f;
        g.pitch+=(Mth.clamp(pitch,-60,40)-g.pitch)*.14f;
        boolean wow=focus!=null && at==focus && grandeur>1.5 && g.trait(10)<.4f;
        g.excited+=((wow?1:0)-g.excited)*.09f;
        // They make way for the player instead of standing in the picture.
        var away=Vec3.ZERO;
        if(who!=null && !seated && !who.isSpectator()) {
            double ax=g.getX()-who.getX(),az=g.getZ()-who.getZ(),far=Math.hypot(ax,az);
            if(far<1.3 && Math.abs(g.getY()-who.getY())<2) away=far<.05?new Vec3(.9,0,0):new Vec3(ax/far*(1.3-far),0,az/far*(1.3-far));
        }
        g.aside=g.aside.add(away.subtract(g.aside).scale(.25));
    }

    // ---- the picture ----

    private final ItemRenderer items;
    private final ModelPart head,hat,bun,mask,brim,torso,skirt,bow,rightLeg,leftLeg,rightArm,leftArm;
    private GuestScene(EntityRendererProvider.Context c) {
        super(c);
        items=c.getItemRenderer();
        shadowRadius=.35f;
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var h=root.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-4,-10,-4,8,10,8).texOffs(24,0).addBox(-1,-3,-6,2,4,2),PartPose.ZERO);
        h.addOrReplaceChild("hat",CubeListBuilder.create().texOffs(32,0).addBox(-4,-10,-4,8,10,8,new CubeDeformation(.45f)),PartPose.ZERO);
        h.addOrReplaceChild("bun",CubeListBuilder.create().texOffs(0,32).addBox(-2,-12.5f,1.5f,4,4,3),PartPose.ZERO);
        h.addOrReplaceChild("mask",CubeListBuilder.create().texOffs(16,32).addBox(-3,-3.5f,-.5f,6,7,1),PartPose.offsetAndRotation(-4.6f,-7,-1,0,1.35f,.2f));
        h.addOrReplaceChild("brim",CubeListBuilder.create().texOffs(0,42).addBox(-7,-7.6f,-7,14,1,14),PartPose.ZERO);
        root.addOrReplaceChild("torso",CubeListBuilder.create().texOffs(0,0).addBox(-4,0,-3,8,12,6),PartPose.ZERO);
        root.addOrReplaceChild("skirt",CubeListBuilder.create().texOffs(0,18).addBox(-4,0,-3,8,9,6,new CubeDeformation(.22f)),PartPose.ZERO);
        root.addOrReplaceChild("bow",CubeListBuilder.create().texOffs(0,34).addBox(-3,0,0,6,5,2),PartPose.offset(0,7,3));
        for(int side=-1;side<=1;side+=2) {
            boolean left=side>0;
            root.addOrReplaceChild(left?"left_leg":"right_leg",CubeListBuilder.create().texOffs(28,0).mirror(left).addBox(-2,0,-2,4,8,4,new CubeDeformation(-.15f)),PartPose.ZERO);
            root.addOrReplaceChild(left?"left_arm":"right_arm",CubeListBuilder.create().mirror(left).texOffs(28,16).addBox(left?-1:-3,-2,-2,4,12,4).texOffs(44,16).addBox(left?-1:-3,-1.7f,-2,4,8,4,new CubeDeformation(.32f)),PartPose.offset(5*side,3,0));
        }
        var baked=LayerDefinition.create(mesh,64,64).bakeRoot();
        head=baked.getChild("head");hat=head.getChild("hat");bun=head.getChild("bun");mask=head.getChild("mask");brim=head.getChild("brim");
        torso=baked.getChild("torso");skirt=baked.getChild("skirt");bow=baked.getChild("bow");
        rightLeg=baked.getChild("right_leg");leftLeg=baked.getChild("left_leg");rightArm=baked.getChild("right_arm");leftArm=baked.getChild("left_arm");
    }
    @Override public ResourceLocation getTextureLocation(Guest g) { return PICTURE; }
    @Override public boolean shouldRender(Guest g,Frustum view,double x,double y,double z) { return g.here() && super.shouldRender(g,view,x,y,z); }

    /** Moves the picture of one cell to its place in the large one. */
    private record Cell(VertexConsumer out,float u,float v) implements VertexConsumer {
        Cell(VertexConsumer out,int n) { this(out,n%ACROSS/(float)ACROSS,n/ACROSS/(float)DOWN); }
        @Override public void addVertex(float x,float y,float z,int color,float u,float v,int overlay,int light,float nx,float ny,float nz) { out.addVertex(x,y,z,color,this.u+u/ACROSS,this.v+v/DOWN,overlay,light,nx,ny,nz); }
        @Override public VertexConsumer addVertex(float x,float y,float z) { out.addVertex(x,y,z);return this; }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { out.setColor(r,g,b,a);return this; }
        @Override public VertexConsumer setUv(float u,float v) { out.setUv(this.u+u/ACROSS,this.v+v/DOWN);return this; }
        @Override public VertexConsumer setUv1(int u,int v) { out.setUv1(u,v);return this; }
        @Override public VertexConsumer setUv2(int u,int v) { out.setUv2(u,v);return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { out.setNormal(x,y,z);return this; }
    }
    private static final String[] TREATS={"festival_fan","candy_apple","cotton_candy","takoyaki","shaved_ice_strawberry","goldfish_red","shaved_ice_blue","frankfurter","ramune","festival_fan","ikayaki","pinwheel"};
    private static ItemStack[] treats;
    private static ItemStack treat(Guest g) {
        if(g.way()==Guest.Way.DANCE || g.trait(11)>.62f) return ItemStack.EMPTY;
        if(treats==null) treats=java.util.Arrays.stream(TREATS).map(n->new ItemStack(Fair.item(n))).toArray(ItemStack[]::new);
        return treats[(int)(g.trait(12)*treats.length)];
    }

    @Override public void render(Guest g,float yaw,float partial,PoseStack pose,MultiBufferSource source,int light) {
        var way=g.way();
        boolean child=g.child(),lady=g.trait(13)<.5f,bench=way==Guest.Way.BENCH,floor=way==Guest.Way.FLOOR;
        int outfit=lady?(int)(g.trait(14)*BOWS):BOWS+(int)(g.trait(14)*(OUTFITS-BOWS)),face=lady?(int)(g.trait(15)*BUNS):BUNS+(int)(g.trait(15)*(HEADS-BUNS));
        float time=g.level().getGameTime()%48000+partial,own=g.trait(16)*100;
        float pace=Mth.lerp(partial,g.paceOld,g.pace),stride=Mth.lerp(partial,g.strideOld,g.stride),thrill=Mth.lerp(partial,g.excitedOld,g.excited);
        var treat=treat(g);

        for(var part:List.of(torso,skirt,rightLeg,leftLeg,bow)) part.resetPose();
        rightArm.resetPose();leftArm.resetPose();head.resetPose();
        skirt.setPos(0,12,0);rightLeg.setPos(-2,16,0);leftLeg.setPos(2,16,0);
        float swing=Mth.sin(stride*(child?7:4.6f))*pace;
        rightLeg.xRot=swing*.5f;leftLeg.xRot=-swing*.5f;
        skirt.zRot=0;skirt.xRot=-.03f*Math.abs(swing);
        rightArm.xRot=-swing*.45f-.05f;leftArm.xRot=swing*.45f-.05f;
        rightArm.zRot=.07f+.02f*Mth.sin(time*.06f+own);leftArm.zRot=-.07f-.02f*Mth.sin(time*.06f+own);
        head.yRot=Mth.DEG_TO_RAD*Mth.wrapDegrees(Mth.rotLerp(partial,g.headYawOld,g.headYaw)-Mth.rotLerp(partial,g.bodyOld,g.body));
        head.xRot=Mth.DEG_TO_RAD*Mth.lerp(partial,g.pitchOld,g.pitch);
        float down=0;
        if(bench || floor) {
            // The skirt is the lap now. On the ground the legs lie straight ahead.
            down=bench?10:10.5f;
            skirt.setPos(0,10.5f,1);skirt.xRot=-1.5f;
            for(var leg:List.of(rightLeg,leftLeg)) { leg.setPos(leg==rightLeg?-2:2,bench?9.5f:10.8f,-7.4f);leg.xRot=bench?-.08f:-1.5f; }
            rightArm.xRot=-.75f;leftArm.xRot=-.75f;rightArm.yRot=-.25f;leftArm.yRot=.25f;
        }
        if(!treat.isEmpty()) {
            boolean fan=treat.is(Fair.item("festival_fan"));
            // Somebody with food has a bite now and then, and a fan cools the face.
            float bite=fan?0:Mth.clamp(Mth.sin(time*.025f+own)*6-5,0,1);
            rightArm.xRot=fan?-1.25f:-.85f-.75f*bite;rightArm.yRot=fan?-.35f+.28f*Mth.sin(time*.34f+own):-.2f-.3f*bite;rightArm.zRot=0;
        }
        if(way==Guest.Way.DANCE) {
            float beat=Math.floorMod(g.level().getGameTime(),(long)Guest.ROUND)/10f+partial/10,lift=Mth.sin(beat*Mth.PI);
            // Hands over the eyes to the left, to the right, down, and a clap at the end of the round
            int part=(int)beat;
            float a=part<2?-2.3f:part<4?-1.5f:part<6?-.5f:-1.35f,b=part<2?-1.2f:part<4?-2.3f:part<6?-.5f:-1.35f;
            rightArm.xRot=a+.15f*lift;leftArm.xRot=b+.15f*lift;
            float in=part>=6?.55f-.35f*Math.abs(lift):0;
            rightArm.yRot=-in;leftArm.yRot=in;
            rightArm.zRot=part<6?.2f:0;leftArm.zRot=part<6?-.2f:0;
            head.yRot=part<2?-.3f:part<4?.3f:0;head.xRot=.05f;
            torso.zRot=0;
            rightLeg.xRot=.3f*lift*(part%2==0?1:-1);leftLeg.xRot=-rightLeg.xRot;
        }
        if(thrill>.02f) {
            // Some point at a large flower, others clap.
            if(g.trait(17)<.45f) { leftArm.xRot=Mth.lerp(thrill,leftArm.xRot,-1.57f+head.xRot);leftArm.yRot=Mth.lerp(thrill,leftArm.yRot,head.yRot); }
            else if(treat.isEmpty()) {
                float clap=.42f-.3f*Math.abs(Mth.sin(time*.55f+own));
                rightArm.xRot=Mth.lerp(thrill,rightArm.xRot,-1.5f);leftArm.xRot=Mth.lerp(thrill,leftArm.xRot,-1.5f);
                rightArm.yRot=Mth.lerp(thrill,rightArm.yRot,-clap);leftArm.yRot=Mth.lerp(thrill,leftArm.yRot,clap);
            }
        }
        // Breathing
        rightArm.y=leftArm.y=3+.12f*Mth.sin(time*.08f+own);

        pose.pushPose();
        var aside=g.asideOld.lerp(g.aside,partial);
        float size=(child?.62f:.9f+.07f*g.trait(18));
        pose.translate(aside.x,0,aside.z);
        pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,g.bodyOld,g.body)));
        pose.scale(-size,-size,size);
        pose.translate(0,-1.501+down/16,0);
        int over=OverlayTexture.NO_OVERLAY;
        var out=source.getBuffer(LOOK);
        var clothes=new Cell(out,outfit);
        for(var part:List.of(torso,skirt,rightLeg,leftLeg,rightArm,leftArm)) part.render(pose,clothes,light,over);
        if(lady) bow.render(pose,clothes,light,over);
        bun.visible=lady && BUN.contains(face);mask.visible=MASK.contains(face);brim.visible=face==STRAW;
        if(child) { pose.pushPose();pose.scale(1.28f,1.28f,1.28f); }
        head.render(pose,new Cell(out,OUTFITS+face),light,over);
        if(child) pose.popPose();
        if(!treat.isEmpty() && g.distanceToSqr(entityRenderDispatcher.camera.getPosition())<36*36) {
            pose.pushPose();
            rightArm.translateAndRotate(pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(1/16f,.125f,-.6f);
            pose.scale(.85f,.85f,.85f);
            items.renderStatic(treat,ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,light,over,pose,source,g.level(),g.getId());
            pose.popPose();
        }
        pose.popPose();
    }
}
