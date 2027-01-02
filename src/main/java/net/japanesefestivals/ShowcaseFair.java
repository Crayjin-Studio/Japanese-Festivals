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
        {"stalls-a","-14 -58.6 9 180 4"},{"stalls-b","10 -58.6 9 180 4"},{"stalls-c","34 -58.6 9 180 4"},{"stalls-d","55 -58.6 9 180 4"},{"sweets","34.5 -58.4 2.6 180 28"},{"sweets2","41.5 -58.4 2.6 180 28"},{"sweets3","48.5 -58.4 2.6 180 28"},{"sweets4","55.5 -58.4 2.6 180 28"},{"sweets5","62.5 -58.4 2.6 180 28"},{"cook","-21.5 -58.4 2.6 180 28"},{"cook2","-14.5 -58.4 2.6 180 28"},{"cook3","-7.5 -58.4 2.6 180 28"},{"cook4","-0.5 -58.4 2.6 180 28"},{"cook5","6.5 -58.4 2.6 180 28"},
        {"fish","13.5 -58.4 2.2 180 40"},{"shoot","20.5 -58.4 2.8 180 5"},{"mask","27.5 -58.4 3 180 10"},{"blocks-a","-10 -57 46 0 22"},{"blocks-b","10 -57 46 0 22"},{"yagura","-12 -55 -30 150 5"},
        {"launch","24 -48 280 -40 28"},{"launch-crew","-10 -57 294 65 14"},{"launch-back","0 -50 325 180 12"}};

    /** Every way to lay out a large ground, side by side. Eye and target in the frame of the ground. */
    private static final int[][] TOUR={{-50,42,-84,-5,0,-15},{45,34,72,0,0,0},{1,2,-60,0,2,-20},{20,2,-5,60,2,-5},{4,7,20,-30,0,40},{-10,5,45,10,3,0},{999,4,0,0,0,0},{999,11,1,0,0,0}};
    private static BlockPos dance;
    private static void grounds(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            mc.options.hideGui=true;
            mc.options.fov().set(75);
            for(String c:new String[]{"time set "+System.getProperty("festival.mark","12300"),"gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode spectator @p"}) mc.player.connection.sendCommand(c);
        }
        int pace=40+TOUR.length*24,i=(k-20)/pace,at=(k-20)%pace;
        if(k<20) return;
        if(i>=9) { mc.stop();return; }
        var f=new Grounds.Frame(new BlockPos(0,-60,400*i),Direction.NORTH);
        if(at==0) mc.player.connection.sendCommand("tp @p 0 -20 "+400*i);
        if(at==10) server.execute(()->{
            var r=RandomSource.create(5);
            var g=new Fairground(f,Long.getLong("festival.seed",5L)+i*7919L,Fairground.Town.values()[i/3],Fairground.View.values()[i%3]);
            long a=System.nanoTime();
            for(int x=Grounds.LEFT;x<=Grounds.RIGHT;x++) for(int z=Grounds.FRONT;z<=Grounds.BACK;z++) server.overworld().setBlock(f.at(x,-1,z),g.floor(x,z,r),18);
            g.build(server.overworld(),null,r);
            dance=g.dance;
            System.out.println("World test ground "+g.town+" "+g.view+" blocks "+g.blocks.size()+" keepers "+g.people.size()+" guests "+g.guests.size()+" ms "+(System.nanoTime()-a)/1000000);
        });
        int n=(at-40)/24,t=(at-40)%24;
        if(at<40) return;
        int[] v=TOUR[n].clone();
        // Around the drum tower
        if(v[0]==999) v=new int[]{dance.getX()+(v[2]==0?9:-13),v[1],dance.getZ()-(v[2]==0?7:13),dance.getX(),2,dance.getZ()};
        var eye=f.at(v[0],v[1],v[2]);
        if(t==0) {
            double dx=v[3]-v[0],dy=v[4]-v[1],dz=v[5]-v[2];
            mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,"tp @p %d.5 %d %d.5 %.1f %.1f",eye.getX(),eye.getY()-1,eye.getZ(),Math.toDegrees(Math.atan2(-dx,dz)),-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz)))));
        }
        if(t==21) shoot(mc,Fairground.Town.values()[i/3]+"-"+Fairground.View.values()[i%3]+"-"+n);
    }

    /** Goldfish after the festival: let go in a pond by a player, scooped up again, and at home in a bowl. */
    private static void fish(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            mc.options.fov().set(60);
            for(String c:new String[]{"time set 6000","gamerule sendCommandFeedback false","gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode survival @p","tp @p 0.5 -60 -1.5 0 38",
                "fill -3 -61 0 2 -61 4 minecraft:water","fill -3 -62 0 2 -62 4 minecraft:sand","setblock 2 -61 4 minecraft:seagrass","setblock -3 -61 3 minecraft:seagrass","setblock -2 -60 4 minecraft:lily_pad","fill -3 -60 5 2 -60 5 minecraft:mossy_cobblestone_slab","setblock 1 -60 6 minecraft:azalea_leaves[persistent=true]",
                "fill -2 -60 -5 2 -60 -5 minecraft:spruce_planks","fill -2 -60 -4 2 -58 -4 minecraft:oak_planks","setblock 1 -59 -5 minecraft:flower_pot","setblock -1 -59 -5 minecraft:lantern",
                "give @p japanese_festivals:goldfish_red 3","give @p japanese_festivals:goldfish_calico 2","give @p japanese_festivals:goldfish_popeye 2","give @p japanese_festivals:poi","give @p minecraft:bread 4"}) mc.player.connection.sendCommand(c);
            server.execute(()->server.overworld().setBlock(new BlockPos(0,-59,-5),Fair.block("goldfish_bowl").defaultBlockState(),3));
        }
        if(k>=20 && k<62 && k%6==0) { mc.player.getInventory().selected=Math.min(2,(k-20)/12);mc.gameMode.useItem(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND);mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND); }
        if(k==64) report(mc,"released");
        if(k==66) { mc.options.hideGui=true;mc.player.connection.sendCommand("tp @p 0 -60 -0.6 0 48"); }
        if(k==110) shoot(mc,"fish-pond");
        if(k==112) mc.player.connection.sendCommand("tp @p 0.5 -61 0.4 0 35");
        if(k==113) mc.player.getInventory().selected=4;
        if(k==150) shoot(mc,"fish-bread");
        if(k==152) {
            mc.player.getInventory().selected=3;
            var near=mc.level.getEntitiesOfClass(Goldfish.Fish.class,mc.player.getBoundingBox().inflate(6));
            if(!near.isEmpty()) { mc.player.connection.sendCommand("tp @p "+near.getFirst().getX()+" "+(near.getFirst().getY()-.5)+" "+(near.getFirst().getZ()-1)); }
        }
        if(k==156) { var near=mc.level.getEntitiesOfClass(Goldfish.Fish.class,mc.player.getBoundingBox().inflate(2.5));if(!near.isEmpty()) mc.gameMode.interact(mc.player,near.getFirst(),net.minecraft.world.InteractionHand.MAIN_HAND); }
        if(k==162) report(mc,"scooped");
        if(k==163) for(String c:new String[]{"tp @p 0.5 -60 -6 0 27","clear @p","give @p japanese_festivals:goldfish_red","give @p japanese_festivals:goldfish_calico","give @p japanese_festivals:goldfish_popeye"}) mc.player.connection.sendCommand(c);
        var bowl=new BlockPos(0,-59,-5);
        if(k==175 || k==181 || k==187) { mc.player.getInventory().selected=(k-175)/6;mc.gameMode.useItemOn(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(bowl.getCenter(),Direction.NORTH,bowl,false)); }
        if(k==200) { if(mc.level.getBlockEntity(bowl) instanceof Goldfish.Home home) System.out.println("World test bowl "+home.fish);shoot(mc,"fish-bowl"); }
        if(k>203 && k<225) mc.player.connection.sendCommand("tp @p 0.5 -59.5 -5.7 0 42");
        if(k==225) shoot(mc,"fish-bowl-top");
        if(k==227) { mc.options.hideGui=false;for(String c:new String[]{"clear @p","give @p japanese_festivals:goldfish_bowl","setblock -1 -59 -5 japanese_festivals:goldfish_bowl","tp @p 0 -60 -6.8 0 18"}) mc.player.connection.sendCommand(c);mc.player.getInventory().selected=0; }
        if(k==260) { shoot(mc,"fish-bowl-hand");mc.options.hideGui=true;mc.player.connection.sendCommand("time set midnight"); }
        if(k==275) shoot(mc,"fish-bowl-night");
        if(k==280) mc.stop();
    }
    private static void report(Minecraft mc,String what) {
        var bags=new java.util.ArrayList<String>();
        for(var s:mc.player.getInventory().items) if(s.getItem() instanceof Goldfish.Bag) bags.add(s.toString());
        System.out.println("World test fish "+what+" in water "+mc.level.getEntitiesOfClass(Goldfish.Fish.class,new net.minecraft.world.phys.AABB(-5,-64,-5,5,-55,9)).stream().map(f->f.breed()+(f.isInWater()?"":" dry")).toList()+" bags "+bags);
    }

    static void tick(Minecraft mc,int k) {
        if(System.getProperty("festival.stand").equals("fair-fish")) { fish(mc,k);return; }
        if(System.getProperty("festival.stand").equals("fair-grounds")) { grounds(mc,k);return; }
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
            var r=RandomSource.create(5);
            var f=new Grounds.Frame(new BlockPos(0,-60,200),Direction.NORTH);
            var g=new Fairground(f,Long.getLong("festival.seed",5L));
            for(int x=Grounds.LEFT;x<=Grounds.RIGHT;x++) for(int z=Grounds.FRONT;z<=Grounds.BACK;z++) server.overworld().setBlock(f.at(x,-1,z),g.floor(x,z,r),18);
            var pad=new Grounds.Frame(f.at(0,0,Grounds.AWAY),f.front());
            for(int x=-Grounds.WIDE;x<=Grounds.WIDE;x++) for(int z=-Grounds.DEEP;z<=Grounds.DEEP;z++) server.overworld().setBlock(pad.at(x,-1,z),Grounds.bare(r),18);
            g.launchSite(pad,Grounds.WIDE);
            g.build(server.overworld(),null,r);
        });
        int n=(k-140)/40,at=(k-140)%40;
        if(k<140) return;
        if(n>=VIEWS.length) { mc.stop();return; }
        if(at==0) mc.player.connection.sendCommand("tp @p "+VIEWS[n][1]);
        if(at==36) shoot(mc,VIEWS[n][0]);
    }
}
