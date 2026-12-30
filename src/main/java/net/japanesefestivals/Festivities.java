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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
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
    private static final ModConfigSpec.DoubleValue VILLAGE,TOWN;
    private static final ModConfigSpec.BooleanValue SHOWS;
    static {
        var b=new ModConfigSpec.Builder();
        VILLAGE=b.comment("Share of newly generated villages that hold a festival.").defineInRange("villageFestivals",.12,0,1);
        TOWN=b.comment("Share of newly generated hot spring towns (Japanese Hot Springs) that hold a festival.").defineInRange("hotSpringTownFestivals",.25,0,1);
        SHOWS=b.comment("Whether pyrotechnicians fire shows at the launch grounds every night.").define("nightlyShows",true);
        CONFIG=b.build();
    }
    /** Structures whose squares may hold a festival. */
    static final TagKey<Structure> PLACES=TagKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath(ID,"holds_festivals"));

    /** Villages that wait until all of their land is there, and launch grounds that fell silent. */
    static final class Diary extends SavedData {
        final Set<BlockPos> waiting=new LinkedHashSet<>();
        final Set<Long> silent=new HashSet<>();
        static Diary of(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new Factory<>(Diary::new,Diary::load,DataFixTypes.LEVEL),ID+"_festivals"); }
        private static Diary load(CompoundTag t,HolderLookup.Provider r) {
            var d=new Diary();
            for(long p:t.getLongArray("Waiting")) d.waiting.add(BlockPos.of(p));
            for(long p:t.getLongArray("Silent")) d.silent.add(p);
            return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider r) {
            t.putLongArray("Waiting",waiting.stream().map(BlockPos::asLong).toList());
            t.putLongArray("Silent",new ArrayList<>(silent));
            return t;
        }
    }

    @SubscribeEvent
    static void born(ChunkEvent.Load event) {
        if(!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel l)) return;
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
    static BlockPos middle(Structure structure,StructureStart start) {
        return structure instanceof JigsawStructure && !start.getPieces().isEmpty()?start.getPieces().getFirst().getBoundingBox().getCenter()
            :start.getChunkPos().getMiddleBlockPosition(start.getBoundingBox().getCenter().getY());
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
        }
        var games=new ArrayList<>(List.of(Grounds.Stall.GOLDFISH,Grounds.Stall.SHOOTING));
        var food=new ArrayList<>(List.of(Grounds.Stall.values()).subList(0,5));
        Collections.shuffle(games,new Random(r.nextLong()));
        Collections.shuffle(food,new Random(r.nextLong()));
        var order=new ArrayList<>(List.of(games.get(0),food.get(0),food.get(1),games.get(1),food.get(2)));
        if(r.nextInt(3)==0) order.add(Grounds.Stall.MASKS);
        if(r.nextInt(3)==0) order.removeLast();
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
            int flag=land.index(site.at(3,0,0));
            if(flag>=0 && land.open[flag] && !land.road[flag] && land.height[flag]==site.origin().getY()) plan.nobori(site,3,0,"stalls");
            built++;
        }
        plan.build(l,null,r);
        return built;
    }

    // ---- launch grounds ----

    /** A launch ground of the seed. It is worked out from the terrain, so it is known before anyone has been there. */
    record Site(ChunkPos chunk,BlockPos middle,BlockPos launch,Direction front) {
        /** Of the launch site. */
        Grounds.Frame frame() { return new Grounds.Frame(launch,front); }
    }
    private static final Map<Long,CompletableFuture<Optional<Site>>> sites=new HashMap<>();
    private static final Map<Site,Long> next=new HashMap<>();
    private static ServerLevel known;
    private static final int MAPPED=6;

    private static RandomSpreadStructurePlacement placement(ServerLevel l) {
        if(!l.structureManager().shouldGenerateStructures()) return null;
        var set=l.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(Venue.SET);
        return set!=null && set.placement() instanceof RandomSpreadStructurePlacement p?p:null;
    }
    /** Judging a place takes many samples of the terrain, so workers do it. */
    private static CompletableFuture<Optional<Site>> find(ServerLevel l,RandomSpreadStructurePlacement p,int cx,int cz) {
        return sites.computeIfAbsent(ChunkPos.asLong(cx,cz),k->CompletableFuture.<Optional<Site>>supplyAsync(()->{
            var source=l.getChunkSource();
            var state=source.getGeneratorState();
            var chunk=p.getPotentialStructureChunk(l.getSeed(),cx*p.spacing(),cz*p.spacing());
            if(!p.isStructureChunk(state,chunk.x,chunk.z)) return Optional.empty();
            var structure=l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(Venue.KEY);
            if(structure==null) return Optional.empty();
            var start=structure.generate(l.registryAccess(),source.getGenerator(),source.getGenerator().getBiomeSource(),source.randomState(),l.getStructureManager(),l.getSeed(),chunk,0,l,structure.biomes()::contains);
            return start.isValid() && start.getPieces().getFirst() instanceof Venue.Site s && start.getPieces().getLast() instanceof Venue.Site t && t.launch?Optional.<Site>of(new Site(chunk,s.middle,t.middle,s.front)):Optional.<Site>empty();
        },Util.backgroundExecutor()).exceptionally(e->Optional.<Site>empty()));
    }
    static Site site(BlockPos middle) { return sites.values().stream().flatMap(cell->cell.getNow(Optional.empty()).stream()).filter(s->s.middle.equals(middle)).findFirst().orElse(null); }
    static boolean known(ServerLevel l,int cx,int cz) { return find(l,placement(l),cx,cz).join().isPresent(); }
    private static void reset(ServerLevel l) {
        if(known==l) return;
        known=l;
        sites.clear();
        next.clear();
    }
    /** Nearest launch ground within a few cells, for maps. */
    static BlockPos nearest(ServerLevel l,BlockPos from) {
        reset(l);
        var p=placement(l);
        if(p==null || l.dimension()!=Level.OVERWORLD) return null;
        int cx=Math.floorDiv(from.getX()>>4,p.spacing()),cz=Math.floorDiv(from.getZ()>>4,p.spacing());
        BlockPos best=null;
        for(int ring=0;ring<=MAPPED && best==null;ring++) {
            var cells=new ArrayList<CompletableFuture<Optional<Site>>>();
            for(int x=-ring;x<=ring;x++) for(int z=-ring;z<=ring;z++) if(Math.max(Math.abs(x),Math.abs(z))==ring) cells.add(find(l,p,cx+x,cz+z));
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
        if(l.dimension()!=Level.OVERWORLD || now%20!=3 || !SHOWS.get()) return;
        long day=l.getDayTime()%24000;
        boolean night=day>=DUSK && day<=END;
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
            }
        }
    }
    /** A crew starts its show for anyone this near. Farther away it would only be a speck above the horizon. */
    static final int AUDIENCE=2560;
    static final int DUSK=13000,FINALE=21400,END=22200;

    private static void show(ServerLevel l,Site site,long day) {
        long now=l.getGameTime();
        var due=next.get(site);
        // Many players may watch the same site.
        if(due!=null && now<due && due-now<2400) return;
        var r=l.random;
        if(due==null) { next.put(site,now+20+r.nextInt(100));return; }
        if(!staffed(l,site)) { next.put(site,now+1200);return; }
        boolean finale=day>=FINALE;
        next.put(site,now+(finale?160+r.nextInt(100):150+r.nextInt(190)));
        programme(l,site,finale);
    }
    /** Without a pyrotechnician nothing goes up. Far from every player the last known state counts. */
    private static boolean staffed(ServerLevel l,Site site) {
        var diary=Diary.of(l);
        long key=site.chunk.toLong();
        var crew=site.frame().at(-18,0,0);
        if(l.isLoaded(crew) && l.areEntitiesLoaded(ChunkPos.asLong(crew))) {
            var start=l.getChunk(site.chunk.x,site.chunk.z).getStartForStructure(l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(Venue.KEY));
            var staff=l.getEntitiesOfClass(Villager.class,new AABB(site.launch).inflate(30,16,30),v->Keepers.works(v,"pyrotechnician"));
            boolean there=start!=null && start.isValid() && !staff.isEmpty();
            if(there?diary.silent.remove(key):diary.silent.add(key)) diary.setDirty();
            staff.forEach(v->v.swing(InteractionHand.MAIN_HAND,true));
        }
        return !diary.silent.contains(key);
    }
    private static final Caliber[] SINGLE={Caliber.FIVE,Caliber.SEVEN,Caliber.SEVEN,Caliber.TEN,Caliber.TEN,Caliber.TWENTY,Caliber.THIRTY};
    private static void programme(ServerLevel l,Site site,boolean finale) {
        var r=l.random;
        var f=site.frame();
        var across=f.front().getClockWise();
        int kind=finale?7:r.nextInt(10);
        if(kind<5) {
            // One to three single shells, one after the other.
            int count=1+r.nextInt(3);
            for(int i=0;i<count;i++) launch(l,f,-Grounds.ROW+4*r.nextInt(Grounds.ROW/2+1),0,r.nextInt(SHELLS.size())+32*SINGLE[r.nextInt(SINGLE.length)].ordinal(),i*(30+r.nextInt(20)),0,across);
        } else if(kind<8) {
            // A starmine of one or two designs from both batteries.
            int a=r.nextInt(SHELLS.size()),b=r.nextInt(SHELLS.size());
            if(finale) a=Shell.GOLDEN_WEEP.ordinal();
            var modes=Salvo.Mode.values();
            var mode=finale?Salvo.Mode.FINALE:modes[r.nextInt(modes.length)];
            for(int side=-10;side<=10;side+=20) {
                var loads=new ArrayList<Integer>();
                for(int i=0;i<Salvo.LIMIT;i++) loads.add((i%3==2?b:a)+32*(finale?Caliber.SEVEN:i%4==3?Caliber.SEVEN:Caliber.FIVE).ordinal());
                var beats=Salvo.beats(mode,mode.start,loads);
                // The batteries take turns, so that every flower can be seen. Both fire everything at the end.
                for(int i=finale || side<0?0:1;i<beats.size();i+=finale?1:2) launch(l,f,side+beats.get(i).station(),-3,loads.get(i),beats.get(i).delay(),beats.get(i).offset(),across);
            }
        } else {
            // Low fans from the front row, with one large shell above.
            var type=new Novelty.Type[]{Novelty.Type.TIGER_TAIL,Novelty.Type.STAR_BOUQUET,Novelty.Type.CRACKLE_FLOWERS}[r.nextInt(3)];
            for(int x=-12;x<=12;x+=6) Festivals.show(l,f.at(x,0,0),new Shot(f.at(x,-1,-4),-1-type.ordinal(),r.nextLong(),(x+12)*2,0,0,f.front().getOpposite().get2DDataValue()));
            launch(l,f,0,0,r.nextInt(SHELLS.size())+32*Caliber.TEN.ordinal(),50,0,across);
        }
        l.playSound(null,f.at(0,0,0),Festivals.sound(Cue.IGNITE),SoundSource.BLOCKS,1,.9f);
    }
    private static void launch(ServerLevel l,Grounds.Frame f,int x,int z,int code,int delay,int offset,Direction across) {
        var from=f.at(x,0,z);
        Festivals.show(l,from,new Shot(from,code,l.random.nextLong(),delay,offset*across.getStepX(),offset*across.getStepZ(),0));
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
            .then(Commands.literal("show").executes(c->{
                var l=c.getSource().getLevel();
                var at=nearest(l,BlockPos.containing(c.getSource().getPosition()));
                var site=site(at);
                if(site==null) { c.getSource().sendFailure(Component.translatable("commands.japanese_festivals.none"));return 0; }
                programme(l,site,false);
                c.getSource().sendSuccess(()->Component.translatable("commands.japanese_festivals.show",at.getX(),at.getZ()),true);
                return 1;
            })));
    }
    @SubscribeEvent static void close(net.neoforged.neoforge.event.level.LevelEvent.Unload event) { if(event.getLevel()==known) { known=null;sites.clear();next.clear(); } }
}
