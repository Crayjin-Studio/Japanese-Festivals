package net.japanesefestivals;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Generated land: "world-village" looks at a festival in a village or town, "world-venue" at a launch ground, "world-far" at its shells from afar. Development only. */
final class ShowcaseWorld {
    private static BlockPos goal;
    private static int from=-1,shots;
    private static void shoot(Minecraft mc,String name) { Screenshot.grab(mc.gameDirectory,System.getProperty("festival.stand")+"-"+name+".png",mc.getMainRenderTarget(),System.out::println); }
    private static void look(Minecraft mc,double x,double y,double z,BlockPos at) {
        double dx=at.getX()+.5-x,dy=at.getY()-y-1.6,dz=at.getZ()+.5-z;
        mc.player.connection.sendCommand(String.format(java.util.Locale.ROOT,"tp @p %.1f %.1f %.1f %.1f %.1f",x,y,z,Math.toDegrees(Math.atan2(-dx,dz)),-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz)))));
    }
    static void tick(Minecraft mc,int k) {
        var server=mc.getSingleplayerServer();
        String kind=System.getProperty("festival.stand").substring(6);
        if(k==1) {
            mc.options.hideGui=true;
            mc.options.fov().set(75);
            for(String c:new String[]{"time set 12400","gamerule doDaylightCycle false","weather clear","gamemode spectator @p"}) mc.player.connection.sendCommand(c);
            server.execute(()->{
                var l=server.overworld();
                long a=System.nanoTime();
                if(kind.equals("roads")) return;
                if(kind.equals("village")) {
                    var towns=net.neoforged.fml.ModList.get().isLoaded("japanese_hot_springs");
                    var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);
                    var set=towns?HolderSet.direct(registry.getHolderOrThrow(ResourceKey.create(Registries.STRUCTURE,ResourceLocation.parse("japanese_hot_springs:onsen_town"))))
                        :registry.getTag(net.minecraft.tags.StructureTags.VILLAGE).orElseThrow();
                    var found=l.getChunkSource().getGenerator().findNearestMapStructure(l,set,BlockPos.ZERO,100,false);
                    if(found!=null) goal=found.getFirst();
                } else {
                    goal=Festivities.nearest(l,BlockPos.ZERO);
                    if(kind.equals("survey")) {
                        int found=0,cells=0;
                        for(int x=-8;x<8;x++) for(int z=-8;z<8;z++) { cells++;if(Festivities.known(l,x,z)) found++; }
                        System.out.println("World test survey "+found+" of "+cells);
                        goal=null;
                    }
                }
                System.out.println("World test goal "+goal+" ms "+(System.nanoTime()-a)/1000000);
                if(goal==null) mc.execute(mc::stop);
            });
        }
        if(kind.equals("roads")) { roads(mc,server,k);return; }
        if(goal==null) return;
        if(from<0) {
            from=k;
            int away=kind.equals("far")?1500:0;
            if(kind.equals("far")) { mc.options.renderDistance().set(8);mc.player.connection.sendCommand("time set 13500"); }
            mc.player.connection.sendCommand("tp @p "+(goal.getX()+away)+" 130 "+goal.getZ());
        }
        int n=k-from;
        if(kind.equals("village")) {
            if(n%20==0) server.execute(()->Festivities.Diary.of(server.overworld()).waiting.stream().filter(p->p.distSqr(goal.atY(p.getY()))<4000).forEach(p->{ goal=p;System.out.println("World test waiting "+p); }));
            if(n<460) return;
            // Centre on what was really built.
            if(n==460) server.execute(()->{
                var l=server.overworld();
                var staff=l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,new net.minecraft.world.phys.AABB(goal).inflate(130,200,130),v->v.getPersistentData().contains("FestivalKeeper"));
                staff.forEach(v->System.out.println("World test keeper "+v.getPersistentData().getCompound("FestivalKeeper").getString("Job")+" "+v.blockPosition()));
                if(!staff.isEmpty()) {
                    int x=0,y=0,z=0;
                    for(var v:staff) { x+=v.getBlockX();y+=v.getBlockY();z+=v.getBlockZ(); }
                    goal=new BlockPos(x/staff.size(),y/staff.size(),z/staff.size());
                }
            });
        } else if(kind.equals("night")) {
            // Nobody asks for this show: the crew fires it by itself.
            if(n==1) Festivals.receive=((java.util.function.Consumer<Festivals.Shot>)s->System.out.println("World test shell "+s.pos()+" at "+n(mc))).andThen(Festivals.receive);
            if(n==300) { mc.player.connection.sendCommand("time set 14500");look(mc,goal.getX()+3,goal.getY()+1.5,goal.getZ()+(Festivities.site(goal).front()==Direction.NORTH?-1:1),Festivities.site(goal).launch().above(60)); }
            // Then the same show over the stalls, and the crew's own ground by day.
            if(n==560) { double z=goal.getZ()+(Festivities.site(goal).front()==Direction.NORTH?-34:34);look(mc,goal.getX()+14,goal.getY()+7,z,Festivities.site(goal).launch().above(52)); }
            if(n>=560 && n<800 && n%120==0) mc.player.connection.sendCommand("festival show");
            if(n==800) { mc.player.connection.sendCommand("time set 9000");var at=Festivities.site(goal).launch();look(mc,at.getX()+22,at.getY()+9,at.getZ()-15,at.offset(-4,0,2)); }
            if(n>400 && n<800 && n%25==0 || n==880) shoot(mc,"%04d".formatted(n));
            if(n==700) server.execute(()->{
                var l=server.overworld();var site=Festivities.site(goal);
                int trees=0;
                for(var p:BlockPos.betweenClosed(site.launch().offset(-24,0,-7),site.launch().offset(24,20,7))) if(l.getBlockState(p).is(net.minecraft.tags.BlockTags.LEAVES) || l.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS)) trees++;
                System.out.println("World test trees in the launch site "+trees+", monsters allowed "+l.getChunkSource().getGenerator().getMobsAt(l.getBiome(goal),l.structureManager(),net.minecraft.world.entity.MobCategory.MONSTER,goal).unwrap().size());
            });
            if(n==890) mc.stop();
            return;
        } else if(kind.equals("venue")) {
            if(n==40) server.execute(()->System.out.println("World test site "+Festivities.site(goal)));
            if(n<360) return;
        }
        if(!kind.equals("far")) {
            int i=(n-470)/50,at=(n-470)%50;
            if(n<470) return;
            double[][] eyes=kind.equals("village")?new double[][]{{-34,26,-34},{34,26,34},{-34,22,34},{18,8,-16},{-16,7,12}}:new double[][]{{-60,45,-60},{60,45,60},{70,60,-70},{-90,70,90},{-20,8,-16},{0,130,.5}};
            if(i>=eyes.length) { mc.stop();return; }
            if(at==0) look(mc,goal.getX()+eyes[i][0],goal.getY()+eyes[i][1],goal.getZ()+eyes[i][2],goal);
            if(at==46) shoot(mc,""+i);
            return;
        }
        if(n==1) {
            Reports.monitor=c->System.out.println("World test heard "+c+" at "+n(mc));
            Festivals.receive=((java.util.function.Consumer<Festivals.Shot>)s->System.out.println("World test shell "+s+" at "+n(mc)+" loaded "+mc.level.isLoaded(s.pos())+" distance "+(int)Math.sqrt(s.pos().distToCenterSqr(mc.player.position())))).andThen(Festivals.receive);
        }
        if(n==160) look(mc,goal.getX()+(shots==0?1500:600),150,goal.getZ(),goal.above(150));
        if(n==200) mc.player.connection.sendCommand("festival show");
        if(n>=230 && n<440 && n%30==0) shoot(mc,"a"+n);
        if(n==460) { look(mc,goal.getX()+600,140,goal.getZ(),goal.above(140)); }
        if(n==500) mc.player.connection.sendCommand("festival show");
        if(n>=530 && n<800 && n%30==0) shoot(mc,"b"+n);
        if(n==820) mc.stop();
    }
    private static final List<BlockPos> held=new ArrayList<>();
    /** Festivals in one settlement of every sort, seen from above. */
    private static void roads(Minecraft mc,net.minecraft.server.MinecraftServer server,int k) {
        if(k==2) server.execute(()->{
            var l=server.overworld();
            var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var names=net.neoforged.fml.ModList.get().isLoaded("japanese_hot_springs")?List.of("japanese_hot_springs:hillside_town","japanese_hot_springs:river_town","japanese_hot_springs:onsen_town")
                :List.of("village_savanna","village_taiga","village_plains","village_snowy","village_desert");
            for(var name:names) {
                var key=ResourceKey.create(Registries.STRUCTURE,ResourceLocation.parse(name));
                var found=l.getChunkSource().getGenerator().findNearestMapStructure(l,HolderSet.direct(registry.getHolderOrThrow(key)),BlockPos.ZERO,60,false);
                if(found==null) { System.out.println("World test roads "+name+" not found");continue; }
                var structure=registry.get(key);
                var at=found.getFirst();
                var middle=Festivities.middle(structure,l.getChunk(at.getX()>>4,at.getZ()>>4,net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure));
                for(int x=-4;x<=4;x++) for(int z=-4;z<=4;z++) l.getChunk((middle.getX()>>4)+x,(middle.getZ()>>4)+z);
                System.out.println("World test roads "+name+" "+middle+" stalls "+Festivities.hold(l,middle,net.minecraft.util.RandomSource.create(5)));
                held.add(middle);
            }
            goal=BlockPos.ZERO;
        });
        if(goal==null) return;
        if(from<0) from=k;
        int n=k-from,i=n/300,at=n%300;
        if(i>=held.size()) { if(n>=held.size()*300+160) mc.stop();return; }
        var p=held.get(i);
        if(at==0) look(mc,p.getX()+.5,p.getY()+48,p.getZ()+1,p);
        if(at==250) shoot(mc,"top"+i);
        if(at==251) look(mc,p.getX()+26,p.getY()+20,p.getZ()+26,p);
        if(at==290) shoot(mc,"side"+i);
    }
    private static int n(Minecraft mc) { return Showcase.t-40-from; }
}
