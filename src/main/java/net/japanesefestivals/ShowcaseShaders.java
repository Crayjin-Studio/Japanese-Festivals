package net.japanesefestivals;

import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;

/** Goes through the named shader packs in one session and photographs the same scenes with each. Development only. */
final class ShowcaseShaders {
    private static final int LENGTH=200;

    private static void use(String pack) {
        try {
            var iris=Class.forName("net.irisshaders.iris.Iris");
            var config=iris.getMethod("getIrisConfig").invoke(null);
            boolean on=!pack.equals("off");
            if(on) config.getClass().getMethod("setShaderPackName",String.class).invoke(config,pack+".zip");
            config.getClass().getMethod("setShadersEnabled",boolean.class).invoke(config,on);
            config.getClass().getMethod("save").invoke(config);
            iris.getMethod("reload").invoke(null);
        } catch(ReflectiveOperationException x) { throw new IllegalStateException(x); }
    }

    static void tick(Minecraft mc,int k) {
        var packs=System.getProperty("festival.shaders").split(",");
        int f=(k-1)%LENGTH;
        if((k-1)/LENGTH>=packs.length) { mc.stop();return; }
        String pack=packs[(k-1)/LENGTH];
        var server=mc.getSingleplayerServer();
        if(f==0) {
            use(pack);
            Sky.shells.clear();Smoke.clear();SparkShow.clear();
            for(String c:new String[]{"time set midnight","weather clear","tp @p 0.5 -60 79 180 -24"}) mc.player.connection.sendCommand(c);
        }
        if(f==9) {
            server.execute(()->{
                var level=server.overworld();
                var p=level.players().getFirst();
                p.getInventory().clearContent();
                
                var pos=new BlockPos(-3,-60,72);
                level.setBlockAndUpdate(pos,Festivals.STAND.get().defaultBlockState());
                var stand=(FanStand.Stand)level.getBlockEntity(pos);
                stand.loads.clear();
                stand.add(Novelty.Type.CRACKLE_FLOWERS,7);
            });
        }
        if(f==15) {
            // One flower stands half behind the roof of the workshop, to see that the level still hides it.
            for(int i=0;i<2;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(i==0?-28:26,-61,6),i==0?2:3,61+i));
            for(int i=-1;i<2;i++) Festivals.receive.accept(new Festivals.Shot(new BlockPos(i*18,-61,45),-1-Novelty.Type.CRACKLE_FLOWERS.ordinal(),5,45,0,0,Direction.NORTH.get2DDataValue()));
        }
        int after=f-15-Caliber.FIVE.riseTicks-1-Reports.LEAD;
        if(after==3) shoot(mc,pack,"flash");
        if(after==22) shoot(mc,pack,"flower");
        if(after==32) {
            server.execute(()->server.overworld().players().getFirst().setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Festivals.TRAY_ITEM.get())));
            for(String c:new String[]{"time set 2000","tp @p -1 -60 74.6 180 28"}) mc.player.connection.sendCommand(c);
        }
        if(after==58) shoot(mc,pack,"day");
        if(after==59) {
            mc.player.connection.sendCommand("time set midnight");
            server.execute(()->server.overworld().players().getFirst().setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Festivals.NOVELTIES.get(Novelty.Type.SUSUKI.ordinal()).get())));
        }
        if(after==62) mc.options.keyUse.setDown(true);
        if(after==88) shoot(mc,pack,"night");
        if(after==89) mc.options.keyUse.setDown(false);
    }
    private static void shoot(Minecraft mc,String pack,String name) {
        if(ShaderPacks.active()==pack.equals("off")) throw new IllegalStateException("Shader pack "+pack);
        Screenshot.grab(mc.gameDirectory,pack+"-"+name+".png",mc.getMainRenderTarget(),System.out::println);
        System.out.println("Shaders OK "+pack+" "+name);
    }
}
