package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;

/** Sits down on everything that people can sit on. Development only. */
final class ShowcaseSeat {
    private static final List<String> KINDS=List.of("spectator_bench","festival_bench","blue_sheet","straw_mat");
    private static void verify(boolean ok,String what) { System.out.println((ok?"Seat test OK ":"Seat test failed: ")+what); }
    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            for(String c:new String[]{"time set 3000","gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode survival @p","tp @p 0.5 -60 3.5 180 20"}) mc.player.connection.sendCommand(c);
            server.execute(()->{ for(int i=0;i<4;i++) for(int x=-1;x<=1;x++) server.overworld().setBlockAndUpdate(new BlockPos(4*i+x,-60,0),Fair.block(KINDS.get(i)).defaultBlockState()); });
        }
        int i=(k-20)/60,at=(k-20)%60;
        if(k<20) return;
        if(i>=4) { mc.stop();return; }
        var p=new BlockPos(4*i,-60,0);
        if(at==0) mc.player.connection.sendCommand("tp @p "+(4*i)+".5 -60 2.5 0 5");
        if(at==10) {
            // As a real click, so that both sides take part
            mc.gameMode.useItemOn(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atBottomCenterOf(p).add(0,.05,0),Direction.UP,p,false));
        }
        if(at==20) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if(at==30) {
            verify(mc.player.getVehicle() instanceof Seat.Place,KINDS.get(i)+" carries, feet at "+(mc.player.getY()+60));
            Screenshot.grab(mc.gameDirectory,"seat-"+i+".png",mc.getMainRenderTarget(),t->{});
        }
        if(at==35 && i<2) mc.options.keyShift.setDown(true);
        if(at==35 && i>1) server.execute(()->server.overworld().destroyBlock(p,false));
        if(at==45) {
            mc.options.keyShift.setDown(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            verify(!mc.player.isPassenger(),"up again at "+mc.player.position());
            server.execute(()->verify(server.overworld().getEntitiesOfClass(Seat.Place.class,new AABB(p).inflate(3)).isEmpty(),"nothing stays behind"));
        }
    }
}
