package net.japanesefestivals;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.concurrent.*;
import net.japanesefestivals.mixin.StructureStateAccessor;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.*;

/**
 * Places for large firework festivals: at most one in a cell of many kilometres, so that nobody at one venue ever hears another.
 * Level land for something this large is rare, so the whole cell is searched for it. Only the noise of the terrain is read,
 * which is known everywhere before any land is there. The visitors' ground and the launch site have a structure each, because a structure
 * cannot reach farther than eight chunks. Both ask here and get the two halves of the same answer.
 */
final class Spots extends RandomSpreadStructurePlacement {
    /** Middle of the visitors' ground and of the launch site. The front is the entrance, the launch site lies behind the back. */
    record Lay(int x,int z,Direction front,int launchX,int launchZ,int wide) {
        ChunkPos chunk(boolean launch) { return new ChunkPos((launch?launchX:x)>>4,(launch?launchZ:z)>>4); }
    }
    static final MapCodec<Spots> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(p->p.seed),
        Codec.intRange(64,4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
        Codec.intRange(0,4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
        RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes").forGetter(p->p.biomes),
        StructureSet.CODEC.fieldOf("avoid").forGetter(p->p.avoid),
        Codec.BOOL.optionalFieldOf("launch_site",false).forGetter(p->p.launch),
        Codec.BOOL.optionalFieldOf("village",false).forGetter(p->p.village)
    ).apply(i,Spots::new));

    private final int seed;
    private final HolderSet<Biome> biomes;
    private final Holder<StructureSet> avoid;
    final boolean launch,village;
    /** Where the terrain of the seed comes from. Known as soon as the first chunk is asked for. */
    private record Land(RandomState noise,BiomeSource source,long seed) {}
    private volatile Land land;
    private record Cell(int x,int z,int wide) {}
    private static final Map<RandomState,Map<Cell,Optional<Lay>>> KNOWN=Collections.synchronizedMap(new WeakHashMap<>());

    /** Cells of the running world whose festival was made by version 0.8.1, with a narrower launch site. The search has to give the same answer there as it did then. */
    static final Set<Long> NARROW=ConcurrentHashMap.newKeySet();
    private static final Set<List<Number>> ASKED=ConcurrentHashMap.newKeySet();

    private Spots(int salt,int spacing,int separation,HolderSet<Biome> biomes,Holder<StructureSet> avoid,boolean launch,boolean village) {
        super(spacing,Math.min(separation,spacing-1),RandomSpreadType.LINEAR,salt);
        this.seed=salt;this.biomes=biomes;this.avoid=avoid;this.launch=launch;this.village=village;
    }
    @Override public StructurePlacementType<?> type() { return Fair.SPOTS.get(); }

    /** The festival of a cell, if there is room for one. */
    Lay lay(RandomState noise,BiomeSource source,long seed,int cellX,int cellZ) {
        return KNOWN.computeIfAbsent(noise,k->new ConcurrentHashMap<>()).computeIfAbsent(new Cell(cellX,cellZ,NARROW.contains(ChunkPos.asLong(cellX,cellZ))?Grounds.NARROW:Grounds.WIDE),
            k->Optional.ofNullable(search(new Land(noise,source,seed),cellX,cellZ,k.wide))).orElse(null);
    }
    Lay lay(ChunkGeneratorStructureState state,int cellX,int cellZ) { return lay(state.randomState(),((StructureStateAccessor)state).japanese_festivals$biomes(),state.getLevelSeed(),cellX,cellZ); }

    /** Told when a world opens, too: one that is explored already may be asked for its festivals before any new chunk is made. */
    void know(ChunkGeneratorStructureState state) {
        if(land==null || land.noise!=state.randomState()) land=new Land(state.randomState(),((StructureStateAccessor)state).japanese_festivals$biomes(),state.getLevelSeed());
    }
    @Override protected boolean isPlacementChunk(ChunkGeneratorStructureState state,int x,int z) {
        know(state);
        var lay=lay(state,Math.floorDiv(x,spacing()),Math.floorDiv(z,spacing()));
        return lay!=null && chunk(land,lay).equals(new ChunkPos(x,z));
    }
    /** Asked by maps and by the command that locates structures. */
    @Override public ChunkPos getPotentialStructureChunk(long seed,int x,int z) {
        var now=land;
        int cx=Math.floorDiv(x,spacing()),cz=Math.floorDiv(z,spacing());
        // Whoever asks for one cell asks for those around it next, so all of them are searched at the same time.
        if(now!=null && now.seed==seed) for(int i=0;i<9;i++) {
            int nx=cx+i%3-1,nz=cz+i/3-1;
            if(i!=4 && ASKED.add(List.<Number>of(seed,nx,nz))) CompletableFuture.runAsync(()->lay(now.noise,now.source,seed,nx,nz),net.minecraft.Util.backgroundExecutor());
        }
        var lay=now==null || now.seed!=seed?null:lay(now.noise,now.source,seed,cx,cz);
        return lay==null?super.getPotentialStructureChunk(seed,x,z):chunk(now,lay);
    }

    // ---- the village beside it ----

    private static final Map<RandomState,Map<Lay,BlockPos>> VILLAGES=Collections.synchronizedMap(new WeakHashMap<>());
    private ChunkPos chunk(Land land,Lay lay) { return village?new ChunkPos(village(land.noise,land.source,land.seed,lay)):lay.chunk(launch); }
    /** Middle of the village that the visitors pass on their way, at the height 0. It lies in front of the entrance, a little to one side where the land is better there. */
    BlockPos village(RandomState noise,BiomeSource source,long seed,Lay lay) {
        return VILLAGES.computeIfAbsent(noise,k->new ConcurrentHashMap<>()).computeIfAbsent(lay,k->{
            var land=new Land(noise,source,seed);
            var f=new Grounds.Frame(new BlockPos(lay.x,0,lay.z),lay.front);
            BlockPos best=null;
            double least=Double.MAX_VALUE;
            for(int away:new int[]{-148,-164}) for(int side:new int[]{0,24,-24,48,-48,72,-72}) {
                var p=f.at(side,0,away);
                int y=height(land,p.getX(),p.getZ());
                double value=Math.abs(side)/60.+(away<-150?.4:0);
                if(y<DRY || y>DRY+60) value+=200;
                else {
                    var around=new Grounds.Frame(p,lay.front);
                    double rough=uneven(land,around,-64,64,-64,40,y);
                    value+=rough>90?20:rough;
                    value+=Math.abs(y-height(land,lay.x,lay.z))*.12;
                }
                if(value<least) { least=value;best=p; }
            }
            return best;
        });
    }

    // ---- looking for level land ----

    private static final int TRIES=7000,GRID=25;
    /** How uneven the land may look in the rough noise. What remains is measured properly, but no more than a few places of each cell. */
    private static final int RELIEF=15,MEASURED=90;
    /** Average distance of the land from its middle height: the most that the grounds can even out, and one that needs no better place. */
    private static final double UNEVEN=4.4,EVEN=1.3;
    /** The rough noise puts the ground about nine blocks lower than it will be in the end. This is just above the sea. */
    private static final int DRY=57,SEA=63;

    private Lay search(Land land,int cellX,int cellZ,int wide) {
        // The launch site has to stay inside the cell as well.
        int edge=(Grounds.AWAY+30>>4)+4,room=spacing()-separation();
        var r=new WorldgenRandom(new LegacyRandomSource(0));
        r.setLargeFeatureWithSalt(land.seed,cellX,cellZ,seed);
        Lay best=null;
        double least=Double.MAX_VALUE;
        int measured=0;
        for(int i=0;i<TRIES && least>EVEN && measured<MEASURED;i++) {
            int x=(cellX*spacing()+edge+r.nextInt(room))*16+8,z=(cellZ*spacing()+edge+r.nextInt(room))*16+8,turn=r.nextInt(4);
            // Most of a cell may be sea, which one look at the continents tells.
            if(land.noise.router().continents().compute(new DensityFunction.SinglePointContext(x,0,z))<-.17) continue;
            int y=height(land,x,z);
            if(y<DRY || y>DRY+45) continue;
            var biome=land.source.getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(y+9),QuartPos.fromBlock(z),land.noise.sampler());
            // Woods can be cleared, but open country gives the better view.
            double wild=biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA)?1.2:0;
            if(!biomes.contains(biome) || settled(land.seed,x,z)) continue;
            if(wild>=least) continue;
            // The part that is the same for all four directions
            var square=new Grounds.Frame(new BlockPos(x,0,z),Direction.NORTH);
            if(!level(land,square,-75,75,-75,75,y)) continue;
            for(int k=0;k<4;k++) {
                var front=Direction.from2DDataValue(turn+k);
                var frame=new Grounds.Frame(new BlockPos(x,0,z),front);
                if(!level(land,frame,Grounds.LEFT-20,Grounds.RIGHT+20,Grounds.FRONT-20,Grounds.BACK+20,y)) continue;
                double here=-1;
                // The mortars need not stand exactly behind it, nor all at the same distance.
                for(int n=0;n<15;n++) {
                    var far=frame.at(new int[]{0,40,-40,75,-75}[n%5],0,Grounds.AWAY+new int[]{0,30,-30}[n/5]);
                    int away=height(land,far.getX(),far.getZ());
                    if(away<DRY || Math.abs(away-y)>18 || settled(land.seed,far.getX(),far.getZ())) continue;
                    var launch=new Grounds.Frame(far,front);
                    if(!level(land,launch,-wide-10,wide+10,-Grounds.DEEP-10,Grounds.DEEP+10,away)) continue;
                    // Nothing may stand between the seats and the sky above the mortars.
                    boolean open=true;
                    int view=wide==Grounds.NARROW?40:80;
                    for(int d=Grounds.BACK+20;d<Grounds.AWAY-40 && open;d+=30) for(int side=-view;side<=view && open;side+=40) {
                        var p=frame.at(side,0,d);
                        open=!solid(land.noise.router().initialDensityWithoutJaggedness(),p.getX(),y+14,p.getZ(),.390625);
                    }
                    if(!open) continue;
                    if(here<0) { measured++;here=uneven(land,frame,Grounds.LEFT-14,Grounds.RIGHT+14,Grounds.FRONT-14,Grounds.BACK+14,y); }
                    double limit=Math.min(UNEVEN,least-wild);
                    if(here>=limit) break;
                    double there=uneven(land,launch,-wide-12,wide+12,-Grounds.DEEP-12,Grounds.DEEP+12,away);
                    if(there>=limit) continue;
                    least=Math.max(here,there)+wild;
                    best=new Lay(x,z,front,far.getX(),far.getZ(),wide);
                }
            }
        }
        return best;
    }
    /** Whether a village may be here. */
    private boolean settled(long seed,int x,int z) {
        if(!(avoid.value().placement() instanceof RandomSpreadStructurePlacement p) || p instanceof Spots) return false;
        int cx=x>>4,cz=z>>4;
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
            var there=p.getPotentialStructureChunk(seed,cx+i*p.spacing(),cz+j*p.spacing());
            if(Math.max(Math.abs(there.x-cx),Math.abs(there.z-cz))<=13) return true;
        }
        return false;
    }
    /** Whether an area is roughly level and dry, as far as the rough noise tells. Two looks at every place are enough for that. */
    private static boolean level(Land land,Grounds.Frame f,int left,int right,int front,int back,int y) {
        var density=land.noise.router().initialDensityWithoutJaggedness();
        for(int u=left;u<=right;u+=GRID) for(int v=front;v<=back;v+=GRID) {
            var p=f.at(u,0,v);
            if(!solid(density,p.getX(),Math.max(DRY,y-RELIEF),p.getZ(),.390625) || solid(density,p.getX(),y+RELIEF,p.getZ(),.390625)) return false;
        }
        return true;
    }
    /** Average distance of the real land from its middle height, or a large number where there are cliffs or much water. A few holes and boulders do not matter. */
    private static double uneven(Land land,Grounds.Frame f,int left,int right,int front,int back,int rough) {
        int across=Math.max(4,(right-left)/18),deep=Math.max(4,(back-front)/18);
        var heights=new int[(across+1)*(deep+1)];
        int n=0,wet=0,allowed=heights.length/10;
        for(int i=0;i<=across;i++) for(int j=0;j<=deep;j++) {
            // The corners of the area come early on this way through it.
            int a=i*7%(across+1),b=j*7%(deep+1);
            if((across+1)%7==0) a=i;
            if((deep+1)%7==0) b=j;
            var p=f.at(left+(right-left)*a/across,0,front+(back-front)*b/deep);
            int h=surface(land,p.getX(),p.getZ(),rough);
            if(h<SEA && ++wet>allowed) return 99;
            heights[n++]=h;
        }
        Arrays.sort(heights);
        int middle=heights[n/2],far=0;
        double sum=0;
        for(int h:heights) {
            int off=Math.abs(h-middle);
            if(off>12 && ++far>allowed) return 99;
            sum+=Math.min(off,14);
        }
        return sum/n;
    }
    /** Where the rough noise begins to be solid, or 0 below the sea. It only ever grows towards the ground. */
    private static int height(Land land,int x,int z) {
        var density=land.noise.router().initialDensityWithoutJaggedness();
        if(!solid(density,x,DRY-1,z,.390625)) return 0;
        if(solid(density,x,DRY+46,z,.390625)) return 999;
        int low=DRY-1,high=DRY+46;
        while(high-low>1) { int y=low+high>>1;if(solid(density,x,y,z,.390625)) low=y;else high=y; }
        return low;
    }
    /** The top of the finished land, caves included. */
    private static int surface(Land land,int x,int z,int rough) {
        var density=land.noise.router().finalDensity();
        int y=rough+28;
        while(y>rough-20 && !solid(density,x,y,z,0)) y-=3;
        for(int up=0;up<2;up++) if(solid(density,x,y+1,z,0)) y++;
        return y;
    }
    private static boolean solid(DensityFunction density,int x,int y,int z,double from) { return density.compute(new DensityFunction.SinglePointContext(x,y,z))>from; }
}
