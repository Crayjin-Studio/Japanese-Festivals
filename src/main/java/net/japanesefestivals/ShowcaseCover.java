package net.japanesefestivals;

import net.minecraft.client.*;
import net.minecraft.core.*;

/** Fire behind a stone wall, behind stained glass, in the open and above the clouds, in every graphics mode. Development only. */
final class ShowcaseCover {
    private static final GraphicsStatus[] MODES={GraphicsStatus.FANCY,GraphicsStatus.FANCY,GraphicsStatus.FAST,GraphicsStatus.FABULOUS,GraphicsStatus.FANCY};
    private static final CloudStatus[] CLOUDS={CloudStatus.FANCY,CloudStatus.OFF,CloudStatus.FAST,CloudStatus.FANCY,CloudStatus.FANCY};
    private static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"cover-"+name+".png",mc.getMainRenderTarget(),System.out::println); }

    static void tick(Minecraft mc,int k) {
        if(k==1) {
            mc.options.hideGui=true;
            for(String c:new String[]{"time set midnight","gamerule doDaylightCycle false","weather clear","gamemode spectator @p","tp @p 0.5 -60 60 180 -38",
                "fill -20 -60 50 -4 -34 50 minecraft:stone","fill 5 -60 50 20 -34 50 minecraft:lime_stained_glass"}) mc.player.connection.sendCommand(c);
        }
        if(k==40+110*4+175) { shoot(mc,"4-fire");return; }
        if(k>40+110*4+109) { if(k==40+110*4+180) mc.stop();return; }
        int f=(k-40)%110,which=(k-40)/110;
        if(k<40) return;
        boolean high=which==4;
        if(f==0) {
            Sky.shells.clear();Smoke.clear();SparkShow.clear();
            mc.options.graphicsMode().set(ShaderPacks.active() && MODES[which]==GraphicsStatus.FABULOUS?GraphicsStatus.FANCY:MODES[which]);
            mc.options.cloudStatus().set(CLOUDS[which]);
            mc.levelRenderer.allChanged();
            if(high) mc.player.connection.sendCommand("tp @p 0.5 150 60 180 -20");
        }
        if(f==28) {
            shoot(mc,which+"-before");
            if(high) Festivals.receive.accept(new Festivals.Shot(new BlockPos(0,60,-120),32*Caliber.FORTY.ordinal()+3,5));
            else {
                for(int i=-1;i<2;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(i*42,-61,5),1+(i+1)/2*2,61+i));
                for(int i=-1;i<2;i+=2) Festivals.receive.accept(new Festivals.Shot(new BlockPos(i*11,-61,40),-1-Novelty.Type.TIGER_TAIL.ordinal(),5,30,0,0,Direction.NORTH.get2DDataValue()));
            }
        }
        if(f==92 && !high) shoot(mc,which+"-fire");
    }
}
