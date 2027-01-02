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
                    if(!kind.equals("survey")) goal=Festivities.nearest(l,BlockPos.ZERO);
                    if(kind.equals("survey")) {
                        // The rules of the programme, for many nights and both sizes of the site
                        int bad=0,least=99999,most=0;
                        for(int wide:new int[]{Grounds.NARROW,Grounds.WIDE}) for(long seed=0;seed<500;seed++) {
                            var plan=new Programme(seed,wide,Direction.SOUTH);
                            least=Math.min(least,plan.length);most=Math.max(most,plan.length);
                            if(plan.parts.size()!=8 || plan.fires.getFirst().at()<0) bad++;
                            for(var part:plan.parts) {
                                var in=plan.fires.stream().filter(x->x.at()>=part.from() && x.at()<=part.to()).toList();
                                for(var x:in) {
                                    if(!x.shell()) { if(part.part()==Programme.Part.INTERLUDE) bad++;continue; }
                                    boolean odd=Programme.ODD.contains(Festivals.Shell.values()[x.kind()%32]);
                                    if(odd && part.part()!=Programme.Part.INTERLUDE) bad++;
                                    if(part.part()==Programme.Part.INTERLUDE) for(var y:in) if(y!=x && y.shell() && Math.abs(y.opens()-x.opens())<90) bad++;
                                }
                            }
                            for(int i=1;i<plan.parts.size();i++) if(plan.parts.get(i).from()<plan.parts.get(i-1).to()) bad++;
                        }
                        System.out.println("World test programme "+(bad==0?"OK":"failed:"+bad)+" length "+least+" to "+most);
                        for(var part:new Programme(7,Grounds.WIDE,Direction.SOUTH).parts) System.out.println("World test part "+part);
                        var all=new ArrayList<Festivities.Site>();
                        int cells=0;
                        for(int x=-3;x<3;x++) for(int z=-3;z<3;z++) Festivities.ask(l,x,z);
                        for(int x=-3;x<3;x++) for(int z=-3;z<3;z++) {
                            cells++;
                            var one=Festivities.known(l,x,z);
                            if(one==null) continue;
                            all.add(one);
                            // The real land against what the search believed
                            int low=999,high=0;
                            var f=new Grounds.Frame(one.middle(),one.front());
                            for(int u=Grounds.LEFT;u<=Grounds.RIGHT;u+=20) for(int v=Grounds.FRONT;v<=Grounds.BACK;v+=20) {
                                var q=f.at(u,0,v);
                                int h=l.getChunkSource().getGenerator().getBaseHeight(q.getX(),q.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,l,l.getChunkSource().randomState());
                                low=Math.min(low,h);high=Math.max(high,h);
                            }
                            System.out.println("World test site "+one+" land "+low+" to "+high);
                        }
                        System.out.println("World test warm");
                        for(var one:all) village(l,one);
                        double near=1e9;
                        for(var one:all) for(var two:all) if(one!=two) near=Math.min(near,Math.sqrt(one.launch().distSqr(two.launch())));
                        System.out.println("World test survey "+all.size()+" of "+cells+", nearest pair "+(int)near+", ms "+(System.nanoTime()-a)/1000000);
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
        } else if(kind.equals("night") && !System.getProperty("festival.mark","").isEmpty()) {
            // One part of the show from the seats. "all" runs through everything.
            String part=System.getProperty("festival.mark");
            var site=Festivities.site(goal);
            if(n==1) {
                Festivals.receive=((java.util.function.Consumer<Festivals.Shot>)s->System.out.println("World test shot "+s.kind()+" opens "+(n(mc)+s.delay()+(s.kind()<0?0:Caliber.of(s.kind()).riseTicks)))).andThen(Festivals.receive);
                server.execute(()->{ var l=server.overworld();hold(l,site.frame(),-site.wide()-20,site.wide()+20,-Grounds.DEEP-20,Grounds.DEEP+20); });
                mc.player.connection.sendCommand("time set 42000");
            }
            var f=new Grounds.Frame(goal,site.front());
            if(n==300) { var e=f.at(9,5,-52);look(mc,e.getX()+.5,e.getY(),e.getZ()+.5,site.launch().above(85)); }
            if(n==400) {
                mc.player.connection.sendCommand("festival show"+(part.equals("all")?"":" "+part));
                var probe=new Programme(7,site.wide(),site.front());
                probe.parts.forEach(p->System.out.println("World test part "+p));
            }
            int end=switch(part) { case "all" -> 9200;case "climax" -> 1750;case "opening" -> 950;case "swell" -> 1350;default -> 1150; };
            if(n>400 && n<end && n%(part.equals("all")?100:10)==0) {
                shoot(mc,part+"%04d".formatted(n));
                System.out.println("World test burning "+n+" shells "+Sky.shells.size()+" lit "+Sky.shells.stream().filter(b->Sky.ticks-b.start>b.caliber.riseTicks).count()+" fps "+mc.getFps());
            }
            if(n==end) mc.stop();
            return;
        } else if(kind.equals("night")) {
            // Nobody asks for this show: the crew fires it by itself.
            if(n==1) Festivals.receive=((java.util.function.Consumer<Festivals.Shot>)s->System.out.println("World test shell "+s.pos()+" at "+n(mc))).andThen(Festivals.receive);
            var site=Festivities.site(goal);
            var f=new Grounds.Frame(goal,site.front());
            if(n==1) server.execute(()->{ var l=server.overworld();hold(l,site.frame(),-Grounds.WIDE-20,Grounds.WIDE+20,-Grounds.DEEP-20,Grounds.DEEP+20); });
            // First the crew at work in the afternoon.
            if(n==1) { mc.player.connection.sendCommand("time set 9000");var e=site.frame().at(-26,7,-15);look(mc,e.getX(),e.getY(),e.getZ(),site.frame().at(-20,0,2)); }
            if(n>=300 && n<900 && n%100==0) {
                shoot(mc,"crew"+n);
                server.execute(()->server.overworld().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,new net.minecraft.world.phys.AABB(site.launch()).inflate(60,20,60)).forEach(v->System.out.println("World test crew "+n+" "+v.getId()+" "+v.blockPosition().subtract(site.launch())+" "+v.getMainHandItem())));
            }
            // A night without a full moon stays quiet.
            if(n==900) { mc.player.connection.sendCommand("time set 38000");var e=f.at(20,10,0);look(mc,e.getX()+.5,e.getY(),e.getZ()+.5,site.launch().above(60)); }
            if(n==1300) { System.out.println("World test full moon from "+n);mc.player.connection.sendCommand("time set 206000"); }
            if(n==1700) { var e=f.at(9,5,-52);look(mc,e.getX()+.5,e.getY(),e.getZ()+.5,site.launch().above(70)); }
            if(n==1900) mc.player.connection.sendCommand("time set 211300");
            if(n==2000) mc.player.connection.sendCommand("festival stop");
            if(n>1300 && n<2100 && n%25==0) shoot(mc,"%04d".formatted(n));
            if(n==2110) mc.stop();
            return;
        } else if(kind.equals("venue")) {
            // Everything is made and tidied before the first picture.
            if(n==1) {
                if(System.getProperty("festival.mark","").startsWith("full")) mc.player.connection.sendCommand("time set 1000");
                server.execute(()->{
                var l=server.overworld();var site=Festivities.site(goal);
                System.out.println("World test site "+site);
                hold(l,new Grounds.Frame(site.middle(),site.front()),-120,120,-260,130);
                village(l,site);
                hold(l,site.frame(),-Grounds.WIDE-20,Grounds.WIDE+20,-Grounds.DEEP-20,Grounds.DEEP+20);
            }); }
            if(!made) {
                if(n%20==10) server.execute(()->{
                    var untidy=Festivities.Diary.of(server.overworld()).untidy;
                    long open=chunks.stream().filter(c->untidy.contains((long)c) || server.overworld().getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(c),net.minecraft.world.level.ChunkPos.getZ(c))==null).count();
                    if(!chunks.isEmpty() && open==0) { System.out.println("World test made after "+n(mc));from+=n(mc)-440;made=true;scan(server.overworld()); }
                });
                return;
            }
        }
        if(!kind.equals("far")) {
            int pace=kind.equals("venue")?90:50,i=(n-470)/pace,at=(n-470)%pace;
            if(n<470) return;
            double[][] eyes=kind.equals("village")?new double[][]{{-34,26,-34},{34,26,34},{-34,22,34},{18,8,-16},{-16,7,12}}:new double[][]{{-120,75,-120},{120,75,120},{0,210,.5},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0},{0,5,0}};
            if(i>=eyes.length) { mc.stop();return; }
            var site=kind.equals("venue")?Festivities.site(goal):null;
            if(at==0 && site!=null && i>2) {
                // Walk through both grounds: eye and target in the frame of the ground.
                int[][] tour={{0,5,-96,0,2,-55},{1,3,-60,0,2,-20},{-60,40,-230,0,0,-100},{70,34,-110,0,0,-170},{20,9,-5,-10,4,90},{20,12,3,20,8,300},{60,40,80,0,0,0},{0,7,-130,0,0,-80},{999,8,0,0,0,0},{-30,60,-60,0,0,-140},
                    {-60,24,-34,0,0,0},{50,14,-28,0,0,0},{-30,4,-9,-10,1,3}};
                int[] v=tour[i-3].clone();
                if(v[0]==999 && town!=null) { look(mc,town.getX()+14,mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING,town.getX()+14,town.getZ()+14)+7,town.getZ()+14,town);return; }
                var f=i<13?new Grounds.Frame(goal,site.front()):site.frame();
                var eye=f.at(v[0],v[1],v[2]);
                look(mc,eye.getX()+.5,eye.getY(),eye.getZ()+.5,f.at(v[3],v[4],v[5]));
            } else if(at==0) look(mc,goal.getX()+eyes[i][0],goal.getY()+eyes[i][1],goal.getZ()+eyes[i][2],goal);
            if(at==pace-4) { shoot(mc,"%02d".formatted(i));System.out.println("World test picture "+i+" fps "+mc.getFps()); }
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
    /** Counts what should not be there any more: floating wood and leaves, fluids, boulders, and edges that are too steep. */
    private static void scan(net.minecraft.server.level.ServerLevel l) {
        var site=Festivities.site(goal);
        for(boolean launch:new boolean[]{false,true}) {
            var f=launch?site.frame():new Grounds.Frame(site.middle(),site.front());
            int left=launch?-Grounds.WIDE:Grounds.LEFT,front=launch?-Grounds.DEEP:Grounds.FRONT,back=launch?Grounds.DEEP:Grounds.BACK,m=Venue.Site.MARGIN-1;
            // What belongs there does not count.
            var plan=new HashSet<BlockPos>();
            for(var start:l.structureManager().startsForStructure(new net.minecraft.world.level.ChunkPos(f.origin()),x->x instanceof Venue)) for(var piece:start.getPieces()) if(piece instanceof Venue.Site x && x.launch==launch) plan.addAll(x.plan().blocks.keySet());
            int wood=0,leaves=0,fluid=0,boulders=0,steep=0,worst=0,holes=0;
            for(int u=left-m;u<=-left+m;u++) {
                int last=-999;
                for(int v=front-m;v<=back+m;v++) {
                    var p=f.at(u,0,v);
                    int top=999;
                    for(int y=30;y>=-12;y--) {
                        if(plan.contains(p.above(y))) { if(y==-1) top=-1;continue; }
                        var s=l.getBlockState(p.above(y));
                        boolean flat=u>=left && u<=-left && v>=front && v<=back;
                        if(!flat && s.is(net.minecraft.tags.BlockTags.LOGS)) { if(wood++==0) System.out.println("World test log at "+p.above(y)+" "+u+" "+v); }
                        if(s.is(net.minecraft.tags.BlockTags.LEAVES)) { if(leaves++==0) System.out.println("World test leaf at "+p.above(y)+" "+u+" "+v); }
                        if(top==999 && !s.getFluidState().isEmpty()) { if(fluid++==0) System.out.println("World test fluid "+s+" at "+p.above(y)+" "+u+" "+v); }
                        if(s.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE)) boulders++;
                        if(top==999 && s.isCollisionShapeFullBlock(l,p.above(y)) && (!flat || y<0)) top=y;
                    }
                    if(u>=left && u<=-left && v>=front && v<=back && top!=-1 && !l.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.DIRT_PATH)) holes++;
                    if(last!=-999 && Math.abs(top-last)>2) { steep++;worst=Math.max(worst,Math.abs(top-last)); }
                    last=top;
                }
            }
            System.out.println("World test scan "+(launch?"launch":"venue")+" wood "+wood+" leaves "+leaves+" fluid "+fluid+" boulders "+boulders+" holes "+holes+" steep "+steep+" worst "+worst);
        }
    }
    private static BlockPos town;
    /** The village beside the ground: how large it became, and whether the road leads there. */
    private static void village(net.minecraft.server.level.ServerLevel l,Festivities.Site site) {
        var set=l.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(Venue.SET);
        var spots=(Spots)set.placement();
        var state=l.getChunkSource().getGeneratorState();
        int cx=Math.floorDiv(site.middle().getX()>>4,spots.spacing()),cz=Math.floorDiv(site.middle().getZ()>>4,spots.spacing());
        var lay=spots.lay(state,cx,cz);
        var at=spots.village(l.getChunkSource().randomState(),l.getChunkSource().getGenerator().getBiomeSource(),l.getSeed(),lay);
        long a=System.nanoTime();
        for(var e:l.getChunk(at.getX()>>4,at.getZ()>>4,net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet()) if(e.getKey() instanceof Hamlet && e.getValue().isValid()) {
            var start=e.getValue();
            long houses=start.getPieces().stream().filter(p->{ var b=p.getBoundingBox();return p instanceof net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece q && q.getElement().getProjection()==net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID && Math.min(b.getXSpan(),b.getZSpan())>4 && b.getYSpan()>3; }).count();
            System.out.println("World test town pieces "+start.getPieces().size()+" houses "+houses+" box "+start.getBoundingBox()+" first "+start.getPieces().getFirst());
            town=start.getPieces().getFirst().getBoundingBox().getCenter();
        }
        System.out.println("World test town at "+at+" from "+site.middle()+" ms "+(System.nanoTime()-a)/1000000);
    }
    private static volatile boolean made;
    private static final Set<Long> chunks=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static void hold(net.minecraft.server.level.ServerLevel l,Grounds.Frame f,int left,int right,int front,int back) {
        BlockPos a=f.at(left,0,front),b=f.at(right,0,back);
        int x0=Math.min(a.getX(),b.getX())>>4,x1=Math.max(a.getX(),b.getX())>>4,z0=Math.min(a.getZ(),b.getZ())>>4,z1=Math.max(a.getZ(),b.getZ())>>4;
        for(int x=x0-1;x<=x1+1;x++) for(int z=z0-1;z<=z1+1;z++) {
            l.setChunkForced(x,z,true);
            if(x>=x0 && x<=x1 && z>=z0 && z<=z1) chunks.add(net.minecraft.world.level.ChunkPos.asLong(x,z));
        }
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
