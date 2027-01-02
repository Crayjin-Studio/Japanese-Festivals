package net.japanesefestivals;

import com.mojang.brigadier.CommandDispatcher;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.commands.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import static net.japanesefestivals.Festivals.*;

/** Decides where festivals take place, and runs the shows of the launch grounds. */
@EventBusSubscriber(modid=Festivals.ID)
final class Festivities {
    private Festivities() {}
    static final ModConfigSpec CONFIG;
    private static final ModConfigSpec.DoubleValue VILLAGE,TOWN,GUESTS;
    private static final ModConfigSpec.BooleanValue SHOWS;
    static {
        var b=new ModConfigSpec.Builder();
        VILLAGE=b.comment("Share of newly generated villages that hold a festival.").defineInRange("villageFestivals",.12,0,1);
        TOWN=b.comment("Share of newly generated hot spring towns (Japanese Hot Springs) that hold a festival.").defineInRange("hotSpringTownFestivals",.25,0,1);
        GUESTS=b.comment("Share of the guests who come to the festivals. 0 leaves the grounds to the people behind the counters.").defineInRange("festivalGuests",1.,0,1);
        SHOWS=b.comment("Whether pyrotechnicians fire shows at the launch grounds. They do so in the nights of the full moon.").define("nightlyShows",true);
        CONFIG=b.build();
    }
    static float guests() { return CONFIG.isLoaded()?(float)(double)GUESTS.get():1; }
    /** Structures whose squares may hold a festival. */
    static final TagKey<Structure> PLACES=TagKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath(ID,"holds_festivals"));

    /** Villages that wait until all of their land is there, chunks of venues that wait for their neighbours, and launch grounds that fell silent. */
    static final class Diary extends SavedData {
        final Set<BlockPos> waiting=new LinkedHashSet<>();
        final Set<Long> silent=new HashSet<>(),untidy=new LinkedHashSet<>();
        /** Cells whose festival dates from version 0.8.1. */
        final Set<Long> narrow=new HashSet<>();
        static Diary of(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new Factory<>(Diary::new,Diary::load,DataFixTypes.LEVEL),ID+"_festivals"); }
        private static Diary load(CompoundTag t,HolderLookup.Provider r) {
            var d=new Diary();
            for(long p:t.getLongArray("Waiting")) d.waiting.add(BlockPos.of(p));
            for(long p:t.getLongArray("Silent")) d.silent.add(p);
            for(long p:t.getLongArray("Untidy")) d.untidy.add(p);
            for(long p:t.getLongArray("Narrow")) d.narrow.add(p);
            return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider r) {
            t.putLongArray("Waiting",waiting.stream().map(BlockPos::asLong).toList());
            t.putLongArray("Silent",new ArrayList<>(silent));
            t.putLongArray("Untidy",new ArrayList<>(untidy));
            t.putLongArray("Narrow",new ArrayList<>(narrow));
            return t;
        }
    }

    @SubscribeEvent
    static void born(ChunkEvent.Load event) {
        if(!(event.getLevel() instanceof ServerLevel l)) return;
        if(!event.isNewChunk()) {
            event.getChunk().getAllStarts().forEach((structure,start)->{ if(structure instanceof Venue && start.isValid()) remember(l,start); });
            return;
        }
        for(var structure:event.getChunk().getAllReferences().keySet()) if(structure instanceof Venue) {
            var diary=Diary.of(l);
            if(diary.untidy.add(event.getChunk().getPos().toLong())) diary.setDirty();
        }
        var starts=event.getChunk().getAllStarts();
        if(starts.isEmpty()) return;
        var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);
        starts.forEach((structure,start)->{
            if(!start.isValid()) return;
            var holder=registry.wrapAsHolder(structure);
            if(!holder.is(PLACES)) return;
            boolean town=holder.unwrapKey().map(k->k.location().getNamespace().equals("japanese_hot_springs")).orElse(false);
            // The same seed gives the same festivals, whoever arrives first.
            var chance=RandomSource.create(l.getSeed()^start.getChunkPos().toLong()*0x9e3779b97f4a7c15L);
            chance.nextInt();
            if(chance.nextDouble()>=(town?TOWN:VILLAGE).get()) return;
            // The first piece of a village is its square. A hot spring town has its square in the middle of its chunk.
            var diary=Diary.of(l);
            diary.waiting.add(middle(structure,start));
            diary.setDirty();
        });
    }
    private static void remember(ServerLevel l,StructureStart start) {
        var p=placement(l);
        if(p==null || !(start.getPieces().getFirst() instanceof Venue.Site site) || site.old || site.wide!=Grounds.NARROW) return;
        long cell=ChunkPos.asLong(Math.floorDiv(start.getChunkPos().x,p.spacing()),Math.floorDiv(start.getChunkPos().z,p.spacing()));
        var diary=Diary.of(l);
        if(!diary.narrow.add(cell)) return;
        diary.setDirty();
        Spots.NARROW.add(cell);
        sites.remove(cell);
    }
    /** Before the first chunk is asked for. */
    @SubscribeEvent
    static void open(net.neoforged.neoforge.event.level.LevelEvent.Load event) {
        if(!(event.getLevel() instanceof ServerLevel l) || l.dimension()!=Level.OVERWORLD) return;
        Spots.NARROW.clear();
        Spots.NARROW.addAll(Diary.of(l).narrow);
        for(var set:l.registryAccess().registryOrThrow(Registries.STRUCTURE_SET)) if(set.placement() instanceof Spots spots) spots.know(l.getChunkSource().getGeneratorState());
    }
    static BlockPos middle(Structure structure,StructureStart start) {
        return structure instanceof JigsawStructure && !start.getPieces().isEmpty()?start.getPieces().getFirst().getBoundingBox().getCenter()
            :start.getChunkPos().getMiddleBlockPosition(start.getBoundingBox().getCenter().getY());
    }
    /** Looks after chunks of venues whose neighbours are all there by now, a few at a time. */
    private static void tidy(ServerLevel l) {
        var diary=Diary.of(l);
        int done=0;
        for(var it=diary.untidy.iterator();it.hasNext() && done<4;) {
            var chunk=new ChunkPos(it.next());
            boolean there=true;
            for(int i=0;i<9 && there;i++) there=l.getChunkSource().getChunkNow(chunk.x+i%3-1,chunk.z+i/3-1)!=null;
            if(!there) continue;
            it.remove();
            diary.setDirty();
            done++;
            var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);
            for(var key:List.of(Venue.KEY,Venue.LAUNCH)) {
                var structure=registry.get(key);
                if(structure==null) continue;
                for(var start:l.structureManager().startsForStructure(SectionPos.bottomOf(l.getChunk(chunk.x,chunk.z)),structure))
                    for(var piece:start.getPieces()) if(piece instanceof Venue.Site site) Gardener.tidy(l,site,chunk);
            }
        }
    }
    private static final int REACH=44;
    private static boolean ready(ServerLevel l,BlockPos p) {
        for(int x=p.getX()-REACH-8>>4;x<=p.getX()+REACH+8>>4;x++) for(int z=p.getZ()-REACH-8>>4;z<=p.getZ()+REACH+8>>4;z++) if(l.getChunkSource().getChunkNow(x,z)==null) return false;
        return true;
    }

    /** Ground that can be walked to from the square, so roofs, gardens behind fences and river beds never qualify. */
    private static final class Land {
        final ServerLevel l;
        final int x0,z0,size=2*REACH+1;
        final int[] height=new int[size*size];
        final boolean[] open=new boolean[size*size],road=new boolean[size*size],used=new boolean[size*size];
        Land(ServerLevel l,BlockPos middle) {
            this.l=l;
            x0=middle.getX()-REACH;z0=middle.getZ()-REACH;
            var free=new boolean[size*size];
            var p=new BlockPos.MutableBlockPos();
            for(int i=0;i<size*size;i++) {
                int x=x0+i%size,z=z0+i/size,y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                height[i]=y;
                var ground=l.getBlockState(p.set(x,y-1,z));
                if(!ground.getFluidState().isEmpty() || ground.is(Blocks.FARMLAND) || ground.is(BlockTags.LOGS) || !Block.isFaceFull(ground.getCollisionShape(l,p),Direction.UP) && !ground.is(Blocks.DIRT_PATH)) continue;
                boolean clear=true;
                for(int k=0;k<4 && clear;k++) {
                    var s=l.getBlockState(p.set(x,y+k,z));
                    clear=s.isAir() || s.canBeReplaced() || s.is(BlockTags.FLOWERS);
                }
                // Keep the way out of every door.
                for(int d=0;d<9 && clear;d++) for(int k=-1;k<2 && clear;k++) if(l.getBlockState(p.set(x+d%3-1,y+k,z+d/3-1)).getBlock() instanceof DoorBlock) clear=false;
                free[i]=clear;
                road[i]=clear && !ground.is(BlockTags.DIRT) && !ground.is(BlockTags.SAND) && !ground.is(BlockTags.BASE_STONE_OVERWORLD) && !ground.is(BlockTags.SNOW) && !ground.is(BlockTags.ICE);
            }
            // The square itself may be a walled well or a pen. The settlement is the connected land with the most road.
            var seen=new boolean[size*size];
            var best=List.<Integer>of();
            int most=-1;
            for(int first=0;first<free.length;first++) {
                if(!free[first] || seen[first]) continue;
                var part=new ArrayList<Integer>(List.of(first));
                seen[first]=true;
                int count=0;
                boolean near=false;
                for(int n=0;n<part.size();n++) {
                    int i=part.get(n);
                    if(road[i]) count++;
                    near|=far(i)<24;
                    for(int d=0;d<4;d++) {
                        int x=i%size+(d==0?1:d==1?-1:0),z=i/size+(d==2?1:d==3?-1:0),j=x+z*size;
                        if(x<0 || z<0 || x>=size || z>=size || seen[j] || !free[j] || Math.abs(height[j]-height[i])>1) continue;
                        seen[j]=true;
                        part.add(j);
                    }
                }
                if(near && count>most) { most=count;best=part; }
            }
            best.forEach(i->open[i]=true);
            streets();
        }
        /** Doorsteps, yards and stray stones are no roads: a road goes on for a while. */
        private void streets() {
            var seen=new boolean[road.length];
            for(int first=0;first<road.length;first++) {
                if(!open[first]) road[first]=false;
                if(!road[first] || seen[first]) continue;
                var part=new ArrayList<Integer>(List.of(first));
                seen[first]=true;
                int x0=size,x1=0,z0=size,z1=0;
                for(int n=0;n<part.size();n++) {
                    int i=part.get(n);
                    x0=Math.min(x0,i%size);x1=Math.max(x1,i%size);z0=Math.min(z0,i/size);z1=Math.max(z1,i/size);
                    for(int d=0;d<9;d++) {
                        int x=i%size+d%3-1,z=i/size+d/3-1,j=x+z*size;
                        if(x<0 || z<0 || x>=size || z>=size || seen[j] || !open[j] || !road[j] || Math.abs(height[j]-height[i])>1) continue;
                        seen[j]=true;
                        part.add(j);
                    }
                }
                if(Math.max(x1-x0,z1-z0)<12) part.forEach(i->road[i]=false);
            }
        }
        /** Ground between the front of a stall and the road, over its whole width. 0 at a straight road; beside a slanting one the far end has some more. */
        private int gap(Grounds.Frame f) {
            int sum=0,least=9,met=0;
            for(int x=-2;x<=2;x++) {
                int n=0;
                while(n<5) {
                    int i=index(f.at(x,0,-2-n));
                    // A lantern or a tree may stand in front of one end.
                    if(i<0 || !open[i]) n=5;
                    else if(road[i]) { met++;break; }
                    else n++;
                }
                sum+=Math.min(n,4);
                least=Math.min(least,n);
            }
            return least>1 || met<3?99:sum;
        }
        private int roads(Grounds.Frame f,int left,int right,int front,int back) {
            int n=0;
            for(int x=left;x<=right;x++) for(int z=front;z<=back;z++) { int i=index(f.at(x,0,z));if(i>=0 && road[i]) n++; }
            return n;
        }
        private int far(int i) { return Math.abs(i%size-REACH)+Math.abs(i/size-REACH); }
        private int index(BlockPos p) {
            int x=p.getX()-x0,z=p.getZ()-z0;
            return x<0 || z<0 || x>=size || z>=size?-1:x+z*size;
        }
        /** Level to build on, or the lowest number if the area does not fit. */
        int fit(Grounds.Frame f,int left,int right,int front,int back,int slope) {
            int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
            for(int x=left;x<=right;x++) for(int z=front;z<=back;z++) {
                int i=index(f.at(x,0,z));
                if(i<0 || !open[i] || used[i]) return Integer.MIN_VALUE;
                low=Math.min(low,height[i]);high=Math.max(high,height[i]);
                if(high-low>slope) return Integer.MIN_VALUE;
            }
            return high;
        }
        void take(Grounds.Frame f,int left,int right,int front,int back) {
            for(int x=left;x<=right;x++) for(int z=front;z<=back;z++) { int i=index(f.at(x,0,z));if(i>=0) used[i]=true; }
        }
        /** Clears plants and fills the low spots under a stall with the ground beside them. */
        void level(Grounds.Frame f,int left,int right,int front,int back) {
            for(int x=left;x<=right;x++) for(int z=front;z<=back;z++) {
                var p=f.at(x,0,z);
                for(int y=0;y<3;y++) if(!l.isEmptyBlock(p.above(y))) l.setBlock(p.above(y),Blocks.AIR.defaultBlockState(),18);
                int i=index(p);
                if(i<0 || height[i]>=p.getY()) continue;
                var ground=l.getBlockState(p.atY(height[i]-1));
                for(int y=height[i];y<p.getY();y++) l.setBlock(p.atY(y),ground,18);
            }
        }
    }

    /** Sets up a festival around the square. Returns the number of stalls that found a place. */
    static int hold(ServerLevel l,BlockPos middle,RandomSource r) {
        var land=new Land(l,middle);
        var plan=new Grounds();
        // The drum tower takes the nearest open square, if there is one.
        Grounds.Frame tower=null;
        double best=26;
        for(int i=0;i<land.open.length;i++) {
            if(!land.open[i] || land.far(i)>=best) continue;
            var f=new Grounds.Frame(new BlockPos(land.x0+i%land.size,0,land.z0+i/land.size),Direction.NORTH);
            int y=land.fit(f,-4,4,-4,4,0);
            if(y==Integer.MIN_VALUE) continue;
            // Better beside a road than on it
            double value=land.far(i)+.4*land.roads(f,-3,3,-3,3);
            if(value>=best) continue;
            best=value;
            tower=new Grounds.Frame(f.origin().atY(y),f.front());
        }
        if(tower!=null) {
            boolean wide=land.fit(new Grounds.Frame(tower.origin().atY(0),tower.front()),-7,7,-4,4,0)!=Integer.MIN_VALUE;
            land.take(tower,-5,5,-5,5);
            land.level(tower,-3,3,-3,3);
            if(wide) land.take(tower,-8,8,-1,1);
            plan.yagura(tower,wide?5:0);
            for(int i=0;i<7;i++) plan.guests.add(new Guest.Visit(Guest.Way.DANCE,tower.foot(0,0,0),360f*(i+.3f*r.nextFloat())/7,tower.at(0,3,0),List.of(tower.origin(),tower.at(4,0,0))));
        }
        var games=new ArrayList<>(List.of(Grounds.Stall.GOLDFISH,Grounds.Stall.SHOOTING));
        var food=new ArrayList<>(List.of(Grounds.Stall.values()).subList(0,5));
        Collections.shuffle(games,new Random(r.nextLong()));
        Collections.shuffle(food,new Random(r.nextLong()));
        var sweets=new ArrayList<>(List.of(Grounds.Stall.values()).subList(7,Grounds.Stall.values().length));
        Collections.shuffle(sweets,new Random(r.nextLong()));
        // The best places go first, so a small village has one of everything that matters.
        var order=new ArrayList<>(List.of(games.get(0),food.get(0),food.get(1),sweets.get(0),games.get(1),food.get(2),sweets.get(1),food.get(3),sweets.get(2),sweets.get(3),food.get(4),food.get(0)));
        for(int i=r.nextInt(4);i>0;i--) order.removeLast();
        int built=0;
        var rows=new ArrayList<BlockPos>();
        for(var kind:order) {
            Grounds.Frame site=null;
            double score=Double.MAX_VALUE;
            for(int i=0;i<land.open.length;i++) {
                if(!land.open[i] || land.used[i]) continue;
                for(var face:Direction.Plane.HORIZONTAL) {
                    double value=land.far(i);
                    if(value>=score) continue;
                    var f=new Grounds.Frame(new BlockPos(land.x0+i%land.size,0,land.z0+i/land.size),face);
                    // Every stall stands at the edge of a road and opens to it. The road itself stays free, but for a ragged edge.
                    int gap=land.gap(f),under=land.roads(f,-2,2,-1,kind.depth());
                    // A wide street or a square has room for the stall itself, at its outer side. Islands in a square, with more paving behind, stay free.
                    boolean wide=under>3 && land.roads(f,-2,2,-4,-2)>12 && land.roads(f,-2,2,kind.depth()+1,kind.depth()+1)<3
                        && land.roads(f,-2,2,kind.depth()+2,kind.depth()+10)<8;
                    if(gap>12 || under>3 && !wide) continue;
                    value+=2*gap+(wide?16:4*under);
                    // The stalls line the same stretch of road.
                    double near=rows.stream().mapToDouble(p->Math.sqrt(p.distSqr(f.origin()))).min().orElse(0);
                    value+=.6*near;
                    if(value>=score) continue;
                    int y=land.fit(f,-2,2,-2,kind.depth(),1);
                    if(y==Integer.MIN_VALUE) continue;
                    score=value;
                    site=new Grounds.Frame(f.origin().atY(y),face);
                }
            }
            if(site==null) continue;
            rows.add(site.origin().atY(0));
            land.take(site,-3,3,-2,kind.depth());
            land.level(site,-2,2,-1,kind.depth());
            plan.stall(site,kind,r);
            // What stands beside it must not stand in a garden or a wall.
            for(int x=-3;x<=3;x+=6) for(int z=0;z<2;z++) {
                int i=land.index(site.at(x,0,z));
                if(i<0 || !land.open[i] || land.height[i]!=site.origin().getY()) for(int y=0;y<2;y++) plan.blocks.remove(site.at(x,y,z));
            }
            int flag=land.index(site.at(3,0,0));
            if(flag>=0 && land.open[flag] && !land.road[flag] && land.height[flag]==site.origin().getY()) plan.nobori(site,3,0,"stalls");
            built++;
        }
        if(built>0) { lights(land,plan,rows,r);benches(land,plan,rows,r);strollers(land,plan,r); }
        plan.build(l,null,r);
        return built;
    }
    private static List<Integer> shuffled(Land land,java.util.function.IntPredicate which,RandomSource r) {
        var all=new ArrayList<Integer>();
        for(int i=0;i<land.open.length;i++) if(land.open[i] && which.test(i)) all.add(i);
        Collections.shuffle(all,new Random(r.nextLong()));
        return all;
    }
    private static boolean near(List<BlockPos> places,int x,int z,double far) { return places.stream().anyMatch(p->Math.hypot(p.getX()-x,p.getZ()-z)<far); }
    /** Lanterns on wires across the roads, from a pole on one side to a pole on the other. */
    private static void lights(Land land,Grounds plan,List<BlockPos> stalls,RandomSource r) {
        String[] lanterns=List.of(new String[]{"lantern_string","red_lantern_string"},new String[]{"red_lantern_string"},new String[]{"white_lantern_string","bulb_string"},new String[]{"bulb_string","lantern_string"}).get(r.nextInt(4));
        boolean paper=r.nextInt(3)==0;
        var done=new ArrayList<BlockPos>();
        for(int i:shuffled(land,i->land.road[i],r)) {
            int x=i%land.size,z=i/land.size;
            if(done.size()>=14) break;
            if(!near(stalls,land.x0+x,land.z0+z,22) || near(done,land.x0+x,land.z0+z,7.5)) continue;
            for(var d:new Direction[]{Direction.EAST,Direction.SOUTH}) {
                int[] end=new int[2];
                boolean fits=true;
                for(int side=0;side<2 && fits;side++) {
                    int n=1,sign=side==0?1:-1;
                    while(n<7 && road(land,x+sign*n*d.getStepX(),z+sign*n*d.getStepZ())) n++;
                    int px=x+sign*n*d.getStepX(),pz=z+sign*n*d.getStepZ(),j=px+pz*land.size;
                    fits=n<7 && px>=0 && pz>=0 && px<land.size && pz<land.size && land.open[j] && !land.used[j] && Math.abs(land.height[j]-land.height[i])<2;
                    end[side]=sign*n;
                }
                if(!fits || end[0]-end[1]<4 || end[0]-end[1]>11) continue;
                int top=land.height[i]+4;
                for(int n=end[1];n<=end[0] && fits;n++) for(int y=top-(n==end[0] || n==end[1]?3:0);y<=top && fits;y++) {
                    var p=new BlockPos(land.x0+x+n*d.getStepX(),y,land.z0+z+n*d.getStepZ());
                    fits=land.l.isEmptyBlock(p) && !plan.blocks.containsKey(p);
                }
                if(!fits) continue;
                String light=lanterns[done.size()%lanterns.length];
                for(int n=end[1];n<=end[0];n++) {
                    var p=new BlockPos(land.x0+x+n*d.getStepX(),top,land.z0+z+n*d.getStepZ());
                    if(n>end[1] && n<end[0]) {
                        plan.put(p,Grounds.state(light,d==Direction.EAST?Direction.NORTH:Direction.EAST));
                        continue;
                    }
                    int j=x+n*d.getStepX()+(z+n*d.getStepZ())*land.size;
                    for(int y=land.height[j];y<top;y++) plan.put(p.atY(y),Grounds.state("festival_pole",Direction.NORTH));
                    plan.put(p,Grounds.state("lantern_pole",Direction.NORTH));
                    land.used[j]=true;
                }
                if(paper) { var p=new BlockPos(land.x0+x,top+1,land.z0+z);if(land.l.isEmptyBlock(p)) plan.put(p,Grounds.state("red_festival_lantern",Direction.NORTH)); }
                done.add(new BlockPos(land.x0+x,0,land.z0+z));
                break;
            }
        }
    }
    private static boolean road(Land land,int x,int z) { return x>=0 && z>=0 && x<land.size && z<land.size && land.road[x+z*land.size]; }
    /** Somewhere to eat what the stalls sell, and flags at the corners. */
    private static void benches(Land land,Grounds plan,List<BlockPos> stalls,RandomSource r) {
        var done=new ArrayList<BlockPos>();
        for(int i:shuffled(land,i->!land.road[i] && !land.used[i],r)) {
            int x=i%land.size,z=i/land.size;
            if(done.size()>=14) break;
            if(!near(stalls,land.x0+x,land.z0+z,20) || near(done,land.x0+x,land.z0+z,5)) continue;
            for(var face:Direction.Plane.HORIZONTAL) {
                if(!road(land,x+face.getStepX(),z+face.getStepZ())) continue;
                var f=new Grounds.Frame(new BlockPos(land.x0+x,0,land.z0+z),face);
                int y=land.fit(f,0,1,0,0,0);
                if(y==Integer.MIN_VALUE || !road(land,f.at(1,0,-1).getX()-land.x0,f.at(1,0,-1).getZ()-land.z0)) continue;
                var at=new Grounds.Frame(f.origin().atY(y),face);
                land.take(f,0,1,0,0);
                if(done.size()%2==0) for(int k=0;k<2;k++) {
                    plan.put(at,k,0,0,"festival_bench");
                    if(r.nextInt(3)>0) plan.guests.add(new Guest.Visit(Guest.Way.BENCH,at.spot(k,.48,0),face.toYRot(),at.at(k,0,0),List.of()));
                } else { plan.nobori(at,0,0,"festival");if(r.nextBoolean()) plan.put(at,1,0,0,"trash_bins"); }
                done.add(new BlockPos(land.x0+x,0,land.z0+z));
                break;
            }
        }
    }
    /** People who wander along the roads of the village. */
    private static void strollers(Land land,Grounds plan,RandomSource r) {
        var roads=shuffled(land,i->land.road[i] && land.far(i)<52,r);
        if(roads.size()<40) return;
        for(int n=0;n<22;n++) {
            int from=roads.get(r.nextInt(roads.size())),last=from,reach=18+r.nextInt(30);
            var before=new HashMap<Integer,Integer>(Map.of(from,from));
            var far=new HashMap<Integer,Integer>(Map.of(from,0));
            var open=new ArrayDeque<>(List.of(from));
            while(!open.isEmpty()) {
                int i=open.remove();
                last=i;
                if(far.get(i)>=reach) break;
                for(int d=0;d<4;d++) {
                    int x=i%land.size+(d==0?1:d==1?-1:0),z=i/land.size+(d==2?1:d==3?-1:0),j=x+z*land.size;
                    if(!road(land,x,z) || land.used[j] || Math.abs(land.height[j]-land.height[i])>1 || before.containsKey(j)) continue;
                    before.put(j,i);far.put(j,far.get(i)+1);open.add(j);
                }
            }
            var way=new ArrayList<BlockPos>();
            for(int i=last,k=0;;i=before.get(i),k++) {
                if(k%4==0 || i==from) way.add(new BlockPos(land.x0+i%land.size,land.height[i],land.z0+i/land.size));
                if(i==from) break;
            }
            if(way.size()>2) plan.guests.add(Guest.Visit.walk(way,.7f));
        }
    }

    // ---- launch grounds ----

    /** A launch ground of the seed. It is worked out from the terrain, so it is known before anyone has been there. */
    record Site(BlockPos middle,BlockPos launch,Direction front,int wide) {
        /** Of the launch site. */
        Grounds.Frame frame() { return new Grounds.Frame(launch,front); }
    }
    private static final Map<Long,CompletableFuture<Optional<Site>>> sites=new HashMap<>();
    private static final Map<Site,Show> shows=new HashMap<>();
    /** A programme that is running. "Start" is its first tick in the time of the game, which goes on when the sun is stopped. */
    private static final class Show {
        final Programme programme;
        final long start,night;
        final int until;
        /** By a command. It needs neither a night nor a crew. */
        final boolean asked;
        int done;
        long day,seen;
        Show(Programme programme,long start,int from,int until,long night,boolean asked) {
            this.programme=programme;this.start=start-from;this.until=until;this.night=night;this.asked=asked;
            while(done<programme.fires.size() && programme.fires.get(done).at()<from) done++;
        }
    }
    private static ServerLevel known;
    private static final int MAPPED=3;

    static Spots placement(ServerLevel l) {
        if(!l.structureManager().shouldGenerateStructures()) return null;
        var set=l.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(Venue.SET);
        return set!=null && set.placement() instanceof Spots p?p:null;
    }
    /** Judging a place takes many samples of the terrain, so workers do it. */
    private static CompletableFuture<Optional<Site>> find(ServerLevel l,Spots p,int cx,int cz) {
        return sites.computeIfAbsent(ChunkPos.asLong(cx,cz),k->CompletableFuture.<Optional<Site>>supplyAsync(()->{
            var lay=p.lay(l.getChunkSource().getGeneratorState(),cx,cz);
            if(lay==null) return Optional.empty();
            var ground=start(l,Venue.KEY,lay.chunk(false));
            var launch=start(l,Venue.LAUNCH,lay.chunk(true));
            return ground==null || launch==null?Optional.<Site>empty():Optional.of(new Site(ground.middle,launch.middle,ground.front,lay.wide()));
        },Util.backgroundExecutor()).exceptionally(e->{
            com.mojang.logging.LogUtils.getLogger().error("Japanese Festivals: cannot look for a venue",e);
            return Optional.<Site>empty();
        }));
    }
    private static Venue.Site start(ServerLevel l,net.minecraft.resources.ResourceKey<Structure> key,ChunkPos chunk) {
        var source=l.getChunkSource();
        var structure=l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(key);
        if(structure==null) return null;
        var start=structure.generate(l.registryAccess(),source.getGenerator(),source.getGenerator().getBiomeSource(),source.randomState(),l.getStructureManager(),l.getSeed(),chunk,0,l,structure.biomes()::contains);
        return start.isValid() && start.getPieces().getFirst() instanceof Venue.Site s?s:null;
    }
    static Site site(BlockPos middle) { return sites.values().stream().flatMap(cell->cell.getNow(Optional.empty()).stream()).filter(s->s.middle.equals(middle)).findFirst().orElse(null); }
    static Site known(ServerLevel l,int cx,int cz) { reset(l);return find(l,placement(l),cx,cz).join().orElse(null); }
    static CompletableFuture<Optional<Site>> ask(ServerLevel l,int cx,int cz) { reset(l);return find(l,placement(l),cx,cz); }
    private static void reset(ServerLevel l) {
        if(known==l) return;
        known=l;
        sites.clear();
        shows.clear();
    }
    /** Nearest launch ground within a few cells, for maps. */
    static BlockPos nearest(ServerLevel l,BlockPos from) {
        reset(l);
        var p=placement(l);
        if(p==null || l.dimension()!=Level.OVERWORLD) return null;
        int cx=Math.floorDiv(from.getX()>>4,p.spacing()),cz=Math.floorDiv(from.getZ()>>4,p.spacing());
        BlockPos best=null;
        for(int ring=1;ring<=MAPPED && best==null;ring++) {
            var cells=new ArrayList<CompletableFuture<Optional<Site>>>();
            for(int x=-ring;x<=ring;x++) for(int z=-ring;z<=ring;z++) if(ring==1 || Math.max(Math.abs(x),Math.abs(z))==ring) cells.add(find(l,p,cx+x,cz+z));
            for(var cell:cells) {
                var site=cell.join();
                if(site.isPresent() && (best==null || site.get().middle.distSqr(from)<best.distSqr(from))) best=site.get().middle;
            }
        }
        return best;
    }

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if(!(event.getLevel() instanceof ServerLevel l)) return;
        long now=l.getGameTime();
        if(now%10==4) tidy(l);
        if(now%40==7) {
            var diary=Diary.of(l);
            for(var it=diary.waiting.iterator();it.hasNext();) {
                var p=it.next();
                if(!ready(l,p)) continue;
                it.remove();
                diary.setDirty();
                hold(l,p,RandomSource.create(l.getSeed()^p.asLong()));
                break;
            }
        }
        if(l.dimension()!=Level.OVERWORLD || now%PACE!=3) return;
        if(known==l) for(var it=shows.entrySet().iterator();it.hasNext();) {
            var show=it.next();
            if(!show.getValue().asked) continue;
            play(l,show.getKey(),show.getValue());
            if(now-show.getValue().start>show.getValue().until) it.remove();
        }
        if(!SHOWS.get()) return;
        long day=l.getDayTime()%24000;
        // Large festivals are held in the nights of the full moon only.
        boolean night=day>=DUSK && day<=END && l.getMoonPhase()==0;
        if(l.players().isEmpty()) return;
        reset(l);
        var p=placement(l);
        if(p==null) return;
        boolean searched=false;
        for(var player:l.players()) {
            int cells=AUDIENCE/(p.spacing()*16)+1,cx=Math.floorDiv(player.getBlockX()>>4,p.spacing()),cz=Math.floorDiv(player.getBlockZ()>>4,p.spacing());
            for(int ring=0;ring<=cells;ring++) for(int x=-ring;x<=ring;x++) for(int z=-ring;z<=ring;z++) {
                if(Math.max(Math.abs(x),Math.abs(z))!=ring) continue;
                // One new cell in a second is enough. Days are used too, so that maps and the first shells need not wait.
                if(!sites.containsKey(ChunkPos.asLong(cx+x,cz+z))) { if(searched) continue;searched=true; }
                var site=find(l,p,cx+x,cz+z).getNow(Optional.empty());
                if(night && site.isPresent() && player.distanceToSqr(site.get().middle.getCenter())<(double)AUDIENCE*AUDIENCE) show(l,site.get(),day);
                else if(!night) site.map(shows::get).filter(s->!s.asked).ifPresent(s->shows.remove(site.get()));
            }
        }
    }
    /** A crew starts its show for anyone this near. Farther away it would only be a speck above the horizon. */
    static final int AUDIENCE=2250;
    static final int DUSK=13000,END=22200;
    private static final int PACE=20;

    /** The show begins at nightfall. Whoever comes later finds it where it would be by then. */
    private static void show(ServerLevel l,Site site,long day) {
        long now=l.getGameTime(),sun=l.getDayTime(),night=sun/24000;
        var s=shows.get(site);
        if(s!=null && s.asked) return;
        // Somebody may have slept or changed the time.
        boolean jumped=s!=null && (sun<s.day || sun-s.day>now-s.seen+200);
        // Where the sun stands still, one show follows the other.
        boolean again=s!=null && sun==s.day && now-s.start>s.until+600;
        if(s==null || s.night!=night || jumped || again) {
            var programme=new Programme(l.getSeed()^site.middle.asLong()^(night+now/24000*(again?1:0))*0x9e3779b97f4a7c15L,site.wide,site.front);
            s=new Show(programme,now,again?0:(int)(day-DUSK),programme.length,night,false);
            shows.put(site,s);
        }
        s.day=sun;s.seen=now;
        play(l,site,s);
    }
    /** Sends whatever leaves the ground until the next look. */
    private static void play(ServerLevel l,Site site,Show show) {
        long t=l.getGameTime()-show.start;
        var fires=show.programme.fires;
        if(show.done>=fires.size() || fires.get(show.done).at()>=Math.min(t+PACE,show.until)) return;
        boolean crew=show.asked || staffed(l,site),lit=false;
        var f=site.frame();
        var across=f.front().getClockWise();
        for(;show.done<fires.size();show.done++) {
            var fire=fires.get(show.done);
            if(fire.at()>=Math.min(t+PACE,show.until)) break;
            // Nobody was near for a while.
            if(!crew || fire.at()<t-PACE) continue;
            var from=f.at(fire.x(),0,fire.z());
            int delay=(int)Math.max(0,fire.at()-t);
            send(l,from,fire.shell()?new Shot(from,fire.kind(),fire.seed(),delay,fire.offset()*across.getStepX(),fire.offset()*across.getStepZ(),0)
                :new Shot(from,fire.kind(),fire.seed(),delay,0,0,0,fire.dials()));
            lit=true;
        }
        if(lit) l.playSound(null,f.at(0,0,0),Festivals.sound(Cue.IGNITE),SoundSource.BLOCKS,1,.9f);
    }
    /** The whole show, or only one part of it, at once. */
    static void ask(ServerLevel l,Site site,Programme.Part part) {
        var programme=new Programme(l.random.nextLong(),site.wide,site.front);
        var stretch=part==null?null:programme.parts.stream().filter(p->p.part()==part).findFirst().orElseThrow();
        reset(l);
        shows.put(site,new Show(programme,l.getGameTime()+10,stretch==null?0:stretch.from(),stretch==null?programme.length:stretch.to(),0,true));
    }
    /** Without a pyrotechnician nothing goes up. Far from every player the last known state counts. */
    private static boolean staffed(ServerLevel l,Site site) {
        var diary=Diary.of(l);
        long key=new ChunkPos(site.launch).toLong();
        // The crew may be anywhere on the site, so it only counts while all of it is there.
        boolean there=true;
        for(int x=-site.wide;x<=site.wide && there;x+=11) for(int z=-Grounds.DEEP;z<=Grounds.DEEP && there;z+=16) {
            var at=site.frame().at(x,0,z);
            there=l.isLoaded(at) && l.areEntitiesLoaded(ChunkPos.asLong(at));
        }
        if(there) {
            var structure=l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(Venue.LAUNCH);
            var start=structure==null?null:l.getChunk(site.launch).getStartForStructure(structure);
            var staff=l.getEntitiesOfClass(Villager.class,new AABB(site.launch).inflate(site.wide+6,16,site.wide+6),v->Keepers.works(v,"pyrotechnician"));
            if(start!=null && start.isValid() && !staff.isEmpty()?diary.silent.remove(key):diary.silent.add(key)) diary.setDirty();
        }
        return !diary.silent.contains(key);
    }
    /** Two venues are always more than twice the audience's distance apart, so nobody ever sees or hears the shows of both. */
    private static void send(ServerLevel l,BlockPos from,Shot shot) {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersNear(l,null,from.getX(),from.getY(),from.getZ(),AUDIENCE,shot);
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d=event.getDispatcher();
        d.register(Commands.literal("festival").requires(s->s.hasPermission(2))
            .then(Commands.literal("hold").executes(c->{
                var l=c.getSource().getLevel();
                int n=hold(l,BlockPos.containing(c.getSource().getPosition()),l.random);
                c.getSource().sendSuccess(()->Component.translatable("commands.japanese_festivals.hold",n),true);
                return n;
            }))
            .then(parts(Commands.literal("show").executes(c->ask(c.getSource(),null))))
            .then(Commands.literal("stop").executes(c->{
                var l=c.getSource().getLevel();
                int n=known==l?(int)shows.values().stream().filter(s->s.asked).count():0;
                if(n==0) { c.getSource().sendFailure(Component.translatable("commands.japanese_festivals.idle"));return 0; }
                shows.values().removeIf(s->s.asked);
                c.getSource().sendSuccess(()->Component.translatable("commands.japanese_festivals.stop"),true);
                return n;
            })));
    }
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> parts(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> show) {
        for(var part:Programme.Part.values()) show.then(Commands.literal(part.name().toLowerCase(Locale.ROOT)).executes(c->ask(c.getSource(),part)));
        return show;
    }
    private static int ask(CommandSourceStack source,Programme.Part part) {
        var l=source.getLevel();
        var at=nearest(l,BlockPos.containing(source.getPosition()));
        var site=site(at);
        if(site==null) { source.sendFailure(Component.translatable("commands.japanese_festivals.none"));return 0; }
        ask(l,site,part);
        source.sendSuccess(()->Component.translatable("commands.japanese_festivals.show",at.getX(),at.getZ()),true);
        return 1;
    }
    @SubscribeEvent static void close(net.neoforged.neoforge.event.level.LevelEvent.Unload event) { if(event.getLevel()==known) { known=null;sites.clear();shows.clear(); } }
}
