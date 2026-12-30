package net.japanesefestivals;

import java.util.*;
import net.createmod.catnip.math.Pointing;
import net.createmod.catnip.render.SuperRenderTypeBuffer;
import net.createmod.ponder.api.level.PonderLevel;
import net.createmod.ponder.api.registration.*;
import net.createmod.ponder.api.scene.*;
import net.createmod.ponder.foundation.*;
import net.createmod.ponder.foundation.element.AnimatedSceneElementBase;
import net.japanesefestivals.BenchWork.Stage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import com.mojang.blaze3d.systems.RenderSystem;
import static net.japanesefestivals.Festivals.*;

/**
 * Ponder scenes (hold W over an item). Ponder comes with Create and some other mods; nothing here is loaded without it.
 * The English text is in the scenes, translations are lang keys "japanese_festivals.ponder.(scene).text_(n)".
 * Machines that join later get their own storyboard here and the same tag.
 */
final class PonderScenes implements PonderPlugin {
    private static final ResourceLocation TAG=id("fireworks");
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID,path); }
    static void register() { PonderIndex.addPlugin(new PonderScenes()); }

    @Override public String getModId() { return ID; }
    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        var shells=new ArrayList<ResourceLocation>();
        SHELLS.forEach(s->shells.add(s.getId()));
        var mortar=new ArrayList<>(shells);
        mortar.add(TUBE.getId());
        mortar.add(GAUGE.getId());
        helper.forComponents(mortar).addStoryBoard("plate_5",PonderScenes::mortar,TAG);
        var battery=new ArrayList<>(shells);
        battery.add(SALVO_ITEM.getId());
        helper.forComponents(battery).addStoryBoard("plate_5",PonderScenes::starmine,TAG);
        var ground=new ArrayList<ResourceLocation>(List.of(GROUND_ITEM.getId()));
        for(var type:Novelty.Type.values()) if(GroundRack.accepts(type)) ground.add(NOVELTIES.get(type.ordinal()).getId());
        helper.forComponents(ground)
            .addStoryBoard("plate_9",PonderScenes::rack,TAG)
            .addStoryBoard("plate_9",PonderScenes::fans,TAG)
            .addStoryBoard("plate_9",PonderScenes::finale,TAG);
        var fan=new ArrayList<ResourceLocation>(List.of(STAND_ITEM.getId()));
        for(var type:Novelty.Type.values()) if(type.fired()) fan.add(NOVELTIES.get(type.ordinal()).getId());
        helper.forComponents(fan).addStoryBoard("plate_9",PonderScenes::stand,TAG);
        helper.forComponents(SALVO_ITEM.getId()).addStoryBoard("plate_9",PonderScenes::finale,TAG);
        helper.forComponents(TRAY_ITEM.getId(),SCOOP.getId(),STARS.getId(),BENCH_ITEM.getId()).addStoryBoard("plate_5",PonderScenes::stars,TAG);
        helper.forComponents(MOLD_ITEM.getId(),CASING.getId(),BENCH_ITEM.getId()).addStoryBoard("plate_5",PonderScenes::casing,TAG);
        helper.forComponents(RACK_ITEM.getId(),FILLED.getId(),STARS.getId(),CASING.getId(),BENCH_ITEM.getId()).addStoryBoard("plate_5",PonderScenes::packing,TAG);
        helper.forComponents(WHEEL_ITEM.getId(),BRUSH.getId(),BARE.getId(),FILLED.getId(),GAUGE.getId(),BENCH_ITEM.getId()).addStoryBoard("plate_5",PonderScenes::wrapping,TAG);
    }
    @Override public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        helper.registerTag(TAG).addToIndex().title("Japanese Fireworks").description("Making shells by hand and firing a show")
            .item(SHELLS.get(Shell.NISHIKI.ordinal()).get(),true,false).register();
        var tag=helper.addToTag(TAG);
        for(var item:List.of(BENCH_ITEM,TRAY_ITEM,MOLD_ITEM,RACK_ITEM,WHEEL_ITEM,TUBE,GAUGE,SALVO_ITEM,GROUND_ITEM,STAND_ITEM)) tag.add(item.getId());
        tag.add(NOVELTIES.get(Novelty.Type.FOUNTAIN.ordinal()).getId());
    }

    // ---- stage directions ----

    /** The real effects of the mod, played on a small scale inside the scene. */
    private static final class Miniature extends AnimatedSceneElementBase {
        private final Vec3 foot;
        private final float scale;
        private final double length;
        private final java.util.function.DoubleConsumer fire;
        private int age;
        Miniature(Vec3 foot,double scale,double length,java.util.function.DoubleConsumer fire) {
            this.foot=foot;this.scale=(float)scale;this.length=length;this.fire=fire;
            forceApplyFade(1);
        }
        @Override public void tick(PonderScene scene) { if(++age>length*20) setVisible(false); }
        @Override public void whileSkipping(PonderScene scene) { tick(scene); }
        @Override protected void renderLast(PonderLevel world,MultiBufferSource buffer,GuiGraphics graphics,float fade,float partial) {
            // Blocks must be on screen first. The light is added over them.
            if(buffer instanceof SuperRenderTypeBuffer batch) batch.draw();
            var stack=RenderSystem.getModelViewStack();
            var local=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(graphics.pose().last().pose())
                .translate((float)foot.x,(float)foot.y,(float)foot.z).scale(scale).translate(-.5f,0,-.5f);
            var back=new Matrix4f(local).invert();
            // The view is parallel, so the eye is a point far along the line of sight.
            Vec3 eye=direction(back,0,0,1).scale(110).add(0,20,0);
            var view=new Matrix4f(local).translate((float)eye.x,(float)eye.y,(float)eye.z);
            stack.pushMatrix();
            stack.set(view);
            RenderSystem.applyModelViewMatrix();
            try {
                Sky.miniature(eye,direction(back,1,0,0),direction(back,0,-1,0),()->fire.accept((age+partial)/20.));
            } finally {
                stack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
        private static Vec3 direction(Matrix4f back,float x,float y,float z) {
            return new Vec3(back.transformDirection(new Vector3f(x,y,z)).normalize());
        }
    }
    private static final BlockPos UNDER=new BlockPos(0,-1,0);
    private static void burst(SceneBuilder scene,Vec3 foot,double scale,Shell shell,Caliber size,long seed,double wait,int dx) {
        scene.addInstruction(s->{
            var bloom=new Sky.Bloom(new Shot(UNDER,shell.ordinal()+32*size.ordinal(),seed,0,dx,0,0));
            s.addElement(new Miniature(foot,scale,wait+size.riseTicks/20.+7,t->bloom.render(t-wait)));
        });
    }
    private static void fountain(SceneBuilder scene,Vec3 foot,double scale,Novelty.Type type,int power,int lean,double wait,long seed) {
        scene.addInstruction(s->{
            var show=new SparkShow(new Shot(UNDER,-1-type.ordinal(),seed,0,lean,power,Direction.NORTH.get2DDataValue()),0);
            s.addElement(new Miniature(foot,scale,wait+show.duration/20.,t->show.render(t-wait)));
        });
    }
    /** A battery that keeps firing its fans. "Phase" is its turn in a row that takes "span" ticks to pass. */
    private static void battery(SceneBuilder scene,Vec3 foot,double scale,Novelty.Type type,int power,Volley.Order order,int phase,int span,long seed) {
        scene.addInstruction(s->{
            var show=new SparkShow(new Shot(UNDER,-1-type.ordinal(),seed,phase,span,power,Direction.NORTH.get2DDataValue()+4*order.ordinal()),0);
            s.addElement(new Miniature(foot,scale,(phase+show.duration)/20.,t->show.render(t-phase/20.)));
        });
    }
    private static void open(SceneBuilder scene,String name,String title,int size) {
        scene.title(name,title);
        scene.configureBasePlate(0,0,size);
        scene.showBasePlate();
        scene.idle(10);
    }
    private static void say(SceneBuilder scene,int ticks,Vec3 at,String text) {
        scene.overlay().showText(ticks).attachKeyFrame().pointAt(at).placeNearTarget().text(text);
        scene.idle(ticks+10);
    }
    private static void place(SceneBuilder scene,SceneBuildingUtil util,BlockPos pos,net.minecraft.world.level.block.state.BlockState state) {
        scene.world().setBlock(pos,state,false);
        scene.world().showSection(util.select().position(pos),Direction.DOWN);
    }
    private static void click(SceneBuilder scene,Vec3 at,int ticks,ItemStack item) {
        var input=scene.overlay().showControls(at,Pointing.DOWN,ticks).rightClick();
        if(!item.isEmpty()) input.withItem(item);
    }
    private static void click(SceneBuilder scene,Vec3 at,int ticks,ItemLike item) { click(scene,at,ticks,new ItemStack(item)); }

    // ---- firing ----

    private static void mortar(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"mortar","Launching a shell",5);
        scene.scaleSceneView(.72f);
        scene.setSceneOffsetY(-2.4f);
        var pos=util.grid().at(2,1,2);
        var top=util.vector().topOf(pos);
        place(scene,util,pos,MORTAR.get().defaultBlockState());
        scene.idle(12);
        click(scene,top,45,Caliber.shell(Shell.NISHIKI.ordinal()));
        scene.idle(8);
        scene.world().modifyBlock(pos,s->s.setValue(Mortar.LOAD,Shell.NISHIKI.ordinal()+1),false);
        say(scene,55,top,"Right-click the mortar with a finished shell to load it");
        var lever=util.grid().at(3,1,2);
        place(scene,util,lever,Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        say(scene,60,top,"An empty hand or a redstone signal fires it. The space above must be clear");
        scene.world().toggleRedstonePower(util.select().position(lever));
        scene.effects().indicateRedstone(lever);
        scene.world().modifyBlock(pos,s->s.setValue(Mortar.LOAD,0),false);
        burst(scene,top,.075,Shell.NISHIKI,Caliber.FIVE,41,0,0);
        scene.idle(120);
        say(scene,70,util.vector().of(2.5,4.5,2.5),"Larger shells climb higher and open wider. The size is chosen with a shell gauge while making them");
        scene.markAsFinished();
    }

    private static void starmine(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"starmine","Firing many shells from a starmine battery",5);
        scene.scaleSceneView(.68f);
        scene.setSceneOffsetY(-2.6f);
        var pos=util.grid().at(2,1,2);
        var top=util.vector().topOf(pos);
        place(scene,util,pos,SALVO.get().defaultBlockState());
        scene.idle(12);
        click(scene,top,50,Caliber.shell(Shell.PEONY.ordinal()));
        say(scene,60,top,"The battery holds up to 12 shells, in any mix of designs and sizes");
        scene.overlay().showControls(top,Pointing.DOWN,50).rightClick().whileSneaking();
        say(scene,70,top,"Sneak and right-click with an empty hand to choose the pattern: sequence, wide, fan, alternating, synchronized or finale");
        place(scene,util,util.grid().at(3,1,2),Blocks.REDSTONE_BLOCK.defaultBlockState());
        scene.effects().indicateRedstone(pos);
        var shells=new Shell[]{Shell.PEONY,Shell.WILLOW,Shell.NISHIKI,Shell.SHIRAGIKU,Shell.CHANGING};
        for(int i=0;i<5;i++) burst(scene,top,.052,shells[i],Caliber.FIVE,90+i,0,(i-2)*21);
        scene.idle(40);
        say(scene,70,util.vector().of(2.5,4.6,2.5),"A redstone signal or an empty hand fires everything that is loaded");
        scene.idle(30);
        scene.markAsFinished();
    }

    private static void rack(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"ground_rack","Lining up ground fireworks",9);
        scene.scaleSceneView(.8f);
        var pos=util.grid().at(4,1,4);
        var top=util.vector().topOf(pos).add(0,-.2,0);
        place(scene,util,pos,GROUND.get().defaultBlockState());
        scene.idle(12);
        click(scene,top,45,NOVELTIES.get(Novelty.Type.FOUNTAIN.ordinal()).get());
        for(int n=1;n<=4;n++) {
            int load=n;
            scene.world().modifyBlock(pos,s->s.setValue(GroundRack.LOAD,load),false);
            scene.idle(4);
        }
        say(scene,60,top,"One rack takes 16 fountains or other ground pieces. A whole stack goes in at once");
        scene.overlay().showControls(top,Pointing.DOWN,50).rightClick().whileSneaking();
        say(scene,70,top,"Sneak and right-click with an empty hand to choose the layout: wall, chase, from the center, fan, crossed, or fans that open in order");
        scene.effects().indicateRedstone(pos);
        scene.world().modifyBlock(pos,s->s.setValue(GroundRack.LOAD,0),false);
        for(int i=-4;i<=4;i++) fountain(scene,util.vector().of(4.5+i*.95,1,4.5),.105,Novelty.Type.FOUNTAIN,i%2==0?26:21,0,0,i*17+200);
        say(scene,90,util.vector().of(4.5,3,4.5),"The load spreads out along the ground on both sides of the rack, about 90 blocks wide for 16 fountains");
        scene.idle(215);
        for(int i=-4;i<=4;i++) fountain(scene,top.add(i*.06,0,0),.115,i%2==0?Novelty.Type.FOUNTAIN:Novelty.Type.JET,i%2==0?30:19,i*13,0,i*17+400);
        say(scene,80,top,"In the fan layout the tubes stay together and lean outwards");
        scene.idle(60);
        scene.markAsFinished();
    }

    private static void fans(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"ground_fans","Fans of comets, stars and crackle",9);
        scene.scaleSceneView(.68f);
        scene.setSceneOffsetY(-2f);
        var pos=util.grid().at(4,1,4);
        var top=util.vector().topOf(pos).add(0,-.2,0);
        place(scene,util,pos,GROUND.get().defaultBlockState());
        scene.idle(12);
        click(scene,top,45,NOVELTIES.get(Novelty.Type.TIGER_TAIL.ordinal()).get());
        for(int n=1;n<=4;n++) {
            int load=n;
            scene.world().modifyBlock(pos,s->s.setValue(GroundRack.LOAD,load),false);
            scene.idle(4);
        }
        say(scene,60,top,"Tiger tails, star bouquets and crackling florets each fire a whole fan, again and again");
        scene.effects().indicateRedstone(pos);
        scene.world().modifyBlock(pos,s->s.setValue(GroundRack.LOAD,0),false);
        for(int i=0;i<5;i++) battery(scene,util.vector().of(1.1+i*1.7,1,4.5),.115,Novelty.Type.TIGER_TAIL,30,Volley.Order.WAVE,i*8,32,i*31+900);
        say(scene,120,util.vector().of(4.5,3.6,4.5),"Three of the layouts open the fans in order: from the left, from the right, or back and forth");
        say(scene,120,util.vector().of(4.5,3.6,4.5),"Left and right are those of whoever placed the rack. The row ends with all fans at once");
        scene.idle(150);
        for(int i=0;i<5;i++) battery(scene,util.vector().of(1.1+i*1.7,1,4.5),.115,i%2==0?Novelty.Type.CRACKLE_FLOWERS:Novelty.Type.STAR_BOUQUET,i%2==0?18:21,Volley.Order.TOGETHER,0,0,i*31+950);
        say(scene,90,util.vector().of(4.5,2.8,4.5),"Different pieces in one rack are spread evenly over the row");
        scene.idle(60);
        scene.markAsFinished();
    }

    /** Turns a stand in the scene and fires one piece from it at the same angles. */
    private static void aim(SceneBuilder scene,BlockPos pos,int... dials) {
        scene.world().modifyBlockEntity(pos,FanStand.Stand.class,s->s.dials=FanStand.Dial.fit(dials));
    }
    private static void shoot(SceneBuilder scene,BlockPos pos,Novelty.Type type,long seed,int... dials) {
        scene.addInstruction(s->{
            var show=new SparkShow(new Shot(BlockPos.ZERO,-1-type.ordinal(),seed,0,0,0,0,FanStand.Dial.fit(dials)),0);
            s.addElement(new Miniature(Vec3.atBottomCenterOf(pos).add(0,.75,0),.13,show.duration/20.,show::render));
        });
    }
    private static void stand(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"fan_stand","Aiming a fan by hand",9);
        scene.scaleSceneView(.8f);
        scene.setSceneOffsetY(-1.2f);
        var pos=util.grid().at(4,1,4);
        var top=util.vector().topOf(pos);
        int[] wide={0,0,0,90,7,28,100,2,40,1},left={330,30,0,30,5,34,100,1,30,2},flat={0,0,0,120,11,20,150,1,30,4};
        place(scene,util,pos,STAND.get().defaultBlockState());
        aim(scene,pos,wide);
        scene.idle(12);
        click(scene,top,45,NOVELTIES.get(Novelty.Type.TIGER_TAIL.ordinal()).get());
        scene.world().modifyBlockEntity(pos,FanStand.Stand.class,s->s.loads.addAll(Collections.nCopies(3,Novelty.Type.TIGER_TAIL)));
        say(scene,70,top,"The fan stand takes 16 tiger tails, star bouquets or crackling florets and fires them in the order of loading");
        scene.overlay().showControls(top,Pointing.DOWN,50).rightClick().whileSneaking();
        say(scene,70,top,"Sneak and right-click with an empty hand to open the settings");
        shoot(scene,pos,Novelty.Type.TIGER_TAIL,11,wide);
        say(scene,90,util.vector().of(4.5,4,4.5),"Set the number of tubes, how wide they spread, the order and the time between them");
        scene.idle(50);
        aim(scene,pos,left);
        scene.idle(10);
        shoot(scene,pos,Novelty.Type.STAR_BOUQUET,12,left);
        say(scene,90,util.vector().of(3.6,4,4),"The direction and two tilts aim the whole fan. Height and flight speed are separate");
        scene.idle(30);
        aim(scene,pos,flat);
        scene.idle(10);
        shoot(scene,pos,Novelty.Type.CRACKLE_FLOWERS,13,flat);
        say(scene,90,top,"Fire with an empty hand or a redstone signal. Stands that touch each other fire together, each with its own settings");
        scene.idle(60);
        scene.markAsFinished();
    }

    private static void finale(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"ground_finale","Fire below, shells above: a finale",9);
        scene.scaleSceneView(.62f);
        scene.setSceneOffsetY(-3.4f);
        for(int x=3;x<=5;x++) {
            place(scene,util,util.grid().at(x,1,4),GROUND.get().defaultBlockState().setValue(GroundRack.LOAD,4));
            scene.idle(4);
        }
        var middle=util.vector().topOf(util.grid().at(4,1,4));
        say(scene,60,middle,"Racks that touch each other, up to 8, act as one long row");
        var battery=util.grid().at(4,1,5);
        place(scene,util,battery,SALVO.get().defaultBlockState());
        say(scene,60,util.vector().topOf(battery),"With a starmine battery next to them, one signal lights both");
        scene.effects().indicateRedstone(battery);
        for(int x=3;x<=5;x++) scene.world().modifyBlock(util.grid().at(x,1,4),s->s.setValue(GroundRack.LOAD,0),false);
        for(int i=-6;i<=6;i++) fountain(scene,util.vector().of(4.5+i*.72,1,4.5),.075,i%3==0?Novelty.Type.JET:Novelty.Type.FOUNTAIN,i%3==0?19:i%2==0?26:21,0,0,i*17+600);
        var shells=new Shell[]{Shell.NISHIKI,Shell.SILVER_FALLS,Shell.NISHIKI,Shell.WILLOW,Shell.NISHIKI};
        for(int i=0;i<5;i++) burst(scene,util.vector().topOf(battery),.075,shells[i],Caliber.FIVE,700+i,.4*Math.abs(i-2),(i-2)*22);
        scene.idle(60);
        say(scene,90,util.vector().of(4.5,2.6,4.5),"The low wall of fire burns for 15 seconds while the shells open above it");
        scene.idle(60);
        scene.markAsFinished();
    }

    // ---- making ----

    private static void table(SceneBuilder scene,SceneBuildingUtil util) {
        place(scene,util,util.grid().at(2,1,2),BENCH.get().defaultBlockState());
        scene.idle(12);
    }
    private static void give(SceneBuilder scene,Vec3 at,ItemStack stack) {
        scene.world().createItemEntity(at.add(0,.25,0),new Vec3(0,.12,0),stack);
    }
    private static final int DESIGN=Shell.PEONY.ordinal();

    private static void stars(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"star_making","Rolling stars",5);
        table(scene,util);
        var top=util.vector().topOf(2,1,2);
        click(scene,top,55,TRAY_ITEM.get());
        say(scene,60,top,"Hold the star tray in the off hand. Materials go into the main hand, one after another");
        click(scene,top,45,new ItemStack(Items.RED_DYE,2));
        say(scene,60,top,"Two dyes of the same color decide the design. Sneak while adding them for the second design of that color");
        click(scene,top,35,Items.GUNPOWDER);
        scene.idle(45);
        click(scene,top,45,ItemStack.EMPTY);
        say(scene,55,top,"Add gunpowder, then rock the tray twice with an empty main hand");
        click(scene,top,45,SCOOP.get());
        for(int i=0;i<3;i++) { give(scene,top,STARS.get().ofDesign(DESIGN));scene.idle(8); }
        say(scene,55,top,"Three scoops give the three portions of stars that one shell needs");
        scene.markAsFinished();
    }
    private static void casing(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"casing","Pressing a paper casing",5);
        table(scene,util);
        var top=util.vector().topOf(2,1,2);
        click(scene,top,45,MOLD_ITEM.get());
        say(scene,50,top,"Hold the casing mold in the off hand and add one sheet of paper");
        click(scene,top,45,ItemStack.EMPTY);
        scene.idle(20);
        give(scene,top,new ItemStack(CASING.get()));
        say(scene,55,top,"Press it with an empty hand, then take out the casing");
        scene.markAsFinished();
    }
    private static void stage(SceneBuilder scene,BlockPos pos,Stage stage) {
        scene.world().modifyBlockEntity(pos,BenchWork.class,work->{
            work.owner=new UUID(0,0);
            work.design=DESIGN;
            work.stage=stage;
            work.start=work.getLevel().getGameTime();
        });
    }
    private static void packing(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"packing","Packing the stars",5);
        var pos=util.grid().at(2,1,2);
        var top=util.vector().topOf(pos);
        place(scene,util,pos,RACK.get().defaultBlockState());
        scene.idle(12);
        click(scene,top,40,CASING.get());
        scene.idle(6);
        stage(scene,pos,Stage.CASE);
        say(scene,45,top,"Put a paper casing on the packing stand");
        for(var next:List.of(Stage.FIRST,Stage.SECOND,Stage.PACKED)) {
            click(scene,top,24,STARS.get().ofDesign(DESIGN));
            scene.idle(4);
            stage(scene,pos,next);
            scene.idle(next==Stage.PACKED?48:32);
        }
        say(scene,60,top,"Add three portions of the same stars. They are set along the wall, with the burst charge in the middle");
        click(scene,top,35,ItemStack.EMPTY);
        scene.idle(8);
        stage(scene,pos,Stage.EMPTY);
        give(scene,top,FILLED.get().ofDesign(DESIGN));
        say(scene,40,top,"Take the filled casing with an empty hand");
        scene.markAsFinished();
    }
    private static void wrapping(SceneBuilder scene,SceneBuildingUtil util) {
        open(scene,"wrapping","Wrapping and finishing a shell",5);
        table(scene,util);
        var top=util.vector().topOf(2,1,2);
        click(scene,top,45,FILLED.get().ofDesign(DESIGN));
        say(scene,55,top,"Hold the wrapping ring in the off hand and mount the filled casing. Close it with an empty hand");
        click(scene,top,35,Items.PAPER);
        scene.idle(45);
        click(scene,top,45,BRUSH.get());
        say(scene,55,top,"Add paper, then paste it on with two strokes of the brush. This layer decides how evenly the shell bursts");
        var gauge=new ItemStack(GAUGE.get());
        Caliber.TEN.apply(gauge);
        click(scene,top,45,gauge);
        give(scene,top,Caliber.shell(DESIGN+32*Caliber.TEN.ordinal()));
        say(scene,60,top,"An empty hand takes a No. 5 shell. A shell gauge in the main hand gives the size set on it");
        scene.markAsFinished();
    }
}
