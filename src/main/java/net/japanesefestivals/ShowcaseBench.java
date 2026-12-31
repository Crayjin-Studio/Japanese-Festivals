package net.japanesefestivals;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;

/** Paints fixed moments of heavy shows again and again, to compare the time and the picture of two versions. Development only. */
final class ShowcaseBench {
    /** Name, distance, moments in ticks. */
    private record Scene(String name,int away,int pitch,int... at) {}
    private static final Scene[] SCENES={new Scene("starmine",110,-28,75,110,140),new Scene("venue",260,-18,120,160,260),new Scene("fans",90,-14,30,100),new Scene("weep",200,-22,150,260)};
    private static int scene=-1,k0,shot=-1;
    private static final List<Integer> fps=new ArrayList<>();
    static void tick(Minecraft mc,int k) {
        if(k==1) {
            mc.options.hideGui=true;
            for(String c:new String[]{"time set midnight","gamerule doDaylightCycle false","weather clear","gamemode spectator @p","tp @p 0.5 -58 0.5 180 -20"}) mc.player.connection.sendCommand(c);
            NeoForge.EVENT_BUS.addListener(ShowcaseBench::paint);
        }
        if(k<60 || scene>=SCENES.length) return;
        if(scene<0 || k-k0>SCENES[scene].at[SCENES[scene].at.length-1]+20) {
            if(++scene>=SCENES.length) { mc.stop();return; }
            k0=k;shot=-1;
            Sky.shells.clear();Smoke.clear();SparkShow.clear();
            load(SCENES[scene]);
            mc.player.connection.sendCommand("tp @p 0.5 -58 0.5 180 "+SCENES[scene].pitch);
        }
        if(scene<SCENES.length) for(int a:SCENES[scene].at) if(k-k0==a) shot=a;
    }
    private static void load(Scene s) {
        int d=s.away;
        switch(s.name) {
            case "starmine","venue" -> {
                // Two batteries in a finale and large single shells above.
                for(int side=-1;side<=1;side+=2) for(int i=0;i<16;i++) shell(side*10+(i%8-4)*2,d,(i*5+(side>0?3:0))%24,i%2==0?Caliber.SEVEN:Caliber.FIVE,i*5,(i%5-2)*9,i);
                for(int i=0;i<4;i++) shell(-24+16*i,d,new int[]{1,12,22,5}[i],i%2==0?Caliber.TEN:Caliber.TWENTY,20*i,0,90+i);
            }
            case "fans" -> { for(int x=-24;x<=24;x+=6) Festivals.receive.accept(new Festivals.Shot(new BlockPos(x,-61,-d),-1-new Novelty.Type[]{Novelty.Type.TIGER_TAIL,Novelty.Type.STAR_BOUQUET,Novelty.Type.CRACKLE_FLOWERS}[Math.floorMod(x/6,3)].ordinal(),x+100,0,0,0,Direction.NORTH.get2DDataValue())); }
            default -> { for(int i=0;i<6;i++) shell(-50+20*i,d,Festivals.Shell.GOLDEN_WEEP.ordinal(),i%2==0?Caliber.TEN:Caliber.SEVEN,i*8,0,i); }
        }
    }
    private static void shell(int x,int d,int design,Caliber size,int delay,int offset,long seed) { Festivals.receive.accept(new Festivals.Shot(new BlockPos(x,-61,-d),design+32*size.ordinal(),seed,delay,offset,0,0)); }

    private static void paint(RenderLevelStageEvent e) {
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || shot<0) return;
        var mc=Minecraft.getInstance();
        String name=SCENES[scene].name+"-"+shot;
        shot=-1;
        long quads=0;
        double cpu=1e9,all=1e9,smoke=1e9;
        // The view of the level is gone by now.
        var stack=RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        stack.pushMatrix();stack.set(new org.joml.Matrix4f(e.getModelViewMatrix()));
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(e.getProjectionMatrix(),com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        var main=mc.getMainRenderTarget();
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
        for(int i=0;i<14;i++) {
            RenderSystem.clearColor(.02f,.03f,.06f,1);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT|GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glFinish();
            long a=System.nanoTime();
            long q=Brush.drawn;
            Sky.paint(e.getCamera(),0);
            quads=Brush.drawn-q;
            long b=System.nanoTime();
            GL11.glFinish();
            long c=System.nanoTime();
            if(i<4) continue;
            cpu=Math.min(cpu,(b-a)/1e6);all=Math.min(all,(c-a)/1e6);
        }
        Screenshot.grab(mc.gameDirectory,System.getProperty("festival.mark","")+name+".png",main,t->{});
        for(int i=0;i<5;i++) {
            GL11.glFinish();
            long a=System.nanoTime();
            RenderSystem.enableBlend();RenderSystem.depthMask(false);RenderSystem.disableCull();
            RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
            Smoke.draw(Sky.ticks,0,main);
            GL11.glFinish();
            smoke=Math.min(smoke,(System.nanoTime()-a)/1e6);
        }
        RenderSystem.enableCull();RenderSystem.depthMask(true);RenderSystem.defaultBlendFunc();RenderSystem.disableBlend();
        System.out.printf(Locale.ROOT,"Bench OK %-14s cpu %6.2f ms, with drawing %7.2f ms, smoke alone %7.2f, shells %.2f, ground %.2f, puffs %.2f, quads %d%n",name,cpu,all,smoke,Sky.cost/1e6,SparkShow.cost/1e6,Smoke.cost/1e6,quads);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }
}
