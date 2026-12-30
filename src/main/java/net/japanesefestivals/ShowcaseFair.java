package net.japanesefestivals;

import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;

/** Stalls, every block, the tower and the launch ground in a flat world. Development only. */
final class ShowcaseFair {
    private static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,"fair-"+name+".png",mc.getMainRenderTarget(),System.out::println); }
    /** x y z yaw pitch */
    private static final String[][] VIEWS={
        {"food-a","42 -57.6 26.5 0 32"},{"food-b","42 -56.6 38.5 0 32"},{"stalls-a","-14 -58.6 9 180 4"},{"stalls-b","10 -58.6 9 180 4"},{"cook","-21.5 -58.4 2.6 180 28"},{"cook2","-14.5 -58.4 2.6 180 28"},{"cook3","-7.5 -58.4 2.6 180 28"},{"cook4","-0.5 -58.4 2.6 180 28"},{"cook5","6.5 -58.4 2.6 180 28"},
        {"fish","13.5 -58.4 2.2 180 40"},{"shoot","20.5 -58.4 2.8 180 5"},{"mask","27.5 -58.4 3 180 10"},{"blocks-a","-10 -57 46 0 22"},{"blocks-b","10 -57 46 0 22"},{"yagura","-12 -55 -30 150 5"},
        {"venue-gate","0.5 -57 163 0 5"},{"venue-street","-31 -57.6 179.5 -90 3"},{"venue-air","-55 -30 160 -50 33"},{"venue-seat","-12 -58 199 0 0"},{"venue-far","-30 -30 150 -10 18"},{"launch","24 -48 280 -40 28"},{"launch-crew","-10 -57 294 65 14"},{"launch-back","0 -50 325 180 12"}};

    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            mc.options.hideGui=true;
            mc.options.fov().set(75);
            for(String c:new String[]{"time set 12300","gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode spectator @p","tp @p 0 -50 0"}) mc.player.connection.sendCommand(c);
            server.execute(()->{
                var l=server.overworld();
                var r=RandomSource.create(5);
                var stalls=Grounds.Stall.values();
                for(int i=0;i<stalls.length;i++) {
                    var g=new Grounds();
                    g.stall(new Grounds.Frame(new BlockPos(-22+7*i,-60,-1),Direction.SOUTH),stalls[i],r);
                    g.build(l,null,r);
                }
                int n=0;
                for(var name:Fair.ITEM.keySet()) if(Fair.BLOCK.containsKey(name) && Fair.block(name) instanceof Served) {
                    for(int e=0;e<3;e++) {
                        var p=new BlockPos(38+n%5*2,-60+n/5,30+3*e+n/5*12);
                        l.setBlock(p,Fair.block("wooden_stall_counter").defaultBlockState(),2);
                        for(int y=-60;y<p.getY();y++) l.setBlock(p.atY(y),Blocks.SMOOTH_STONE.defaultBlockState(),2);
                        l.setBlock(p.above(),Fair.block(name).defaultBlockState().setValue(Served.EATEN,2-e),18);
                    }
                    n++;
                }
                int i=0;
                for(var b:Fair.BLOCK.values()) {
                    var s=b.get().defaultBlockState();
                    if(s.hasProperty(HorizontalDirectionalBlock.FACING)) s=s.setValue(HorizontalDirectionalBlock.FACING,Direction.NORTH);
                    var p=new BlockPos(20-i%20*2,-60+i/20,50+i/20*3);
                    for(int y=-60;y<p.getY();y++) l.setBlock(p.atY(y),Blocks.SMOOTH_STONE.defaultBlockState(),2);
                    l.setBlock(p,s,18);
                    i++;
                }
                var g=new Grounds();
                g.yagura(new Grounds.Frame(new BlockPos(-20,-60,-42),Direction.SOUTH),6);
                g.build(l,null,r);
                for(int cx=-3;cx<=2;cx++) for(int cz=10;cz<=20;cz++) l.setChunkForced(cx,cz,true);
            });
        }
        if(k==60) server.execute(()->{
            var g=new Grounds();
            var r=RandomSource.create(5);
            var f=new Grounds.Frame(new BlockPos(0,-60,200),Direction.NORTH);
            for(int x=Grounds.LEFT;x<=Grounds.RIGHT;x++) for(int z=Grounds.FRONT;z<=Grounds.BACK;z++) server.overworld().setBlock(f.at(x,-1,z),Grounds.floor(x,z,r),18);
            g.venue(f,r);
            var pad=new Grounds.Frame(f.at(0,0,Grounds.AWAY),f.front());
            for(int x=-Grounds.WIDE;x<=Grounds.WIDE;x++) for(int z=-Grounds.DEEP;z<=Grounds.DEEP;z++) server.overworld().setBlock(pad.at(x,-1,z),Grounds.bare(r),18);
            g.launchSite(pad);
            g.build(server.overworld(),null,r);
        });
        int n=(k-140)/40,at=(k-140)%40;
        if(k<140) return;
        if(n>=VIEWS.length) { mc.stop();return; }
        if(at==0) mc.player.connection.sendCommand("tp @p "+VIEWS[n][1]);
        if(at==36) shoot(mc,VIEWS[n][0]);
    }
}
