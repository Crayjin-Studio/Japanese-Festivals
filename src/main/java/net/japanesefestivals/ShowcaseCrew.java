package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;

/** A launch site on flat land, to watch the crew at work for a minute. Development only. */
final class ShowcaseCrew {
    private static final Grounds.Frame PAD=new Grounds.Frame(new BlockPos(0,-60,0),Direction.NORTH);
    private static final Map<Villager,BlockPos> last=new HashMap<>();
    private static final Map<Villager,Integer> walked=new HashMap<>(),carried=new HashMap<>();
    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        if(k==1) {
            for(String c:new String[]{"time set 9000","gamerule doDaylightCycle false","gamerule doMobSpawning false","weather clear","gamemode spectator @p","tp @p -74 -54 -14 -35 22"}) mc.player.connection.sendCommand(c);
            mc.options.hideGui=true;
        }
        if(k==40) server.execute(()->{
            var g=new Grounds();
            g.launchSite(PAD,Grounds.WIDE);
            for(int x=-Grounds.WIDE;x<=Grounds.WIDE;x++) for(int z=-Grounds.DEEP;z<=Grounds.DEEP;z++) server.overworld().setBlock(PAD.at(x,-1,z),Grounds.bare(server.overworld().random),18);
            g.build(server.overworld(),null,server.overworld().random);
        });
        if(k>60 && k%10==0) server.execute(()->server.overworld().getEntitiesOfClass(Villager.class,new AABB(PAD.origin()).inflate(100)).forEach(v->{
            var p=v.blockPosition();
            var before=last.put(v,p);
            if(before!=null) walked.merge(v,before.distManhattan(p),Integer::sum);
            if(!v.getMainHandItem().isEmpty()) carried.merge(v,1,Integer::sum);
        }));
        if(k>100 && k%150==0) {
            var v=mc.level.getEntitiesOfClass(Villager.class,new AABB(PAD.origin()).inflate(100)).stream().filter(w->!w.getMainHandItem().isEmpty()).findFirst().orElse(null);
            Screenshot.grab(mc.gameDirectory,"crew-%04d.png".formatted(k),mc.getMainRenderTarget(),t->{});
            if(v!=null) mc.player.connection.sendCommand(String.format(Locale.ROOT,"tp @p %.1f %.1f %.1f facing %.1f %.1f %.1f",v.getX()+2.5,v.getY()+1,v.getZ()+3,v.getX(),v.getY()+1,v.getZ()));
        }
        if(k==1500) server.execute(()->{
            walked.forEach((v,n)->System.out.println("Crew test "+(n>15 && Math.abs(v.getX())<Grounds.WIDE && Math.abs(v.getZ())<Grounds.DEEP?"OK":"failed:")+" walked "+n+" blocks, carried a shell for "+carried.getOrDefault(v,0)*10+" ticks, now at "+v.position()));
            mc.execute(mc::stop);
        });
    }
}
