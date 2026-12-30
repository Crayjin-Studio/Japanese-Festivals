package net.japanesefestivals;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.function.IntBinaryOperator;
import java.util.stream.IntStream;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;

/** The ground of a large firework festival. It needs a wide piece of nearly flat land, which makes it rarer still. */
final class Venue extends Structure {
    static final MapCodec<Venue> CODEC=simpleCodec(Venue::new);
    static final ResourceKey<Structure> KEY=ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath(Festivals.ID,"fireworks_venue"));
    static final ResourceKey<StructureSet> SET=ResourceKey.create(Registries.STRUCTURE_SET,KEY.location());
    static final ResourceKey<LootTable> STORES=ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.fromNamespaceAndPath(Festivals.ID,"chests/launch_stores"));
    /** Terrain adaptation evens out about this much. */
    private static final int RELIEF=12,STEP=17;
    private static final int[][] PLACES=IntStream.range(0,25).mapToObj(i->new int[]{(i%5-2)*STEP,(i/5-2)*STEP}).sorted(Comparator.comparingInt(p->p[0]*p[0]+p[1]*p[1])).toArray(int[][]::new);
    /** Pieces have to stay within eight chunks of the start. */
    private static final int REACH=126;

    private Venue(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return Fair.VENUE.get(); }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var heights=new HashMap<Long,Integer>();
        IntBinaryOperator land=(x,z)->heights.computeIfAbsent(ChunkPos.asLong(x,z),k->c.chunkGenerator().getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState()));
        int x0=c.chunkPos().getMiddleBlockX(),z0=c.chunkPos().getMiddleBlockZ(),sea=c.chunkGenerator().getSeaLevel();
        int turn=c.random().nextInt(4);
        long seed=c.random().nextLong();
        // Both grounds move to the nearest pieces of land that are level enough.
        for(int[] at:PLACES) {
            var middle=level(land,x0+at[0],z0+at[1],2,2,STEP,STEP,sea,RELIEF);
            if(middle==null) continue;
            for(int i=0;i<4;i++) {
                var front=Direction.from2DDataValue(turn+i);
                var back=front.getOpposite();
                int x=at[0]+back.getStepX()*Grounds.AWAY,z=at[1]+back.getStepZ()*Grounds.AWAY;
                if(Math.max(Math.abs(x),Math.abs(z))>REACH) continue;
                boolean along=front.getAxis()==Direction.Axis.Z;
                var launch=level(land,x0+x,z0+z,along?2:1,along?1:2,along?12:8,along?8:12,sea,RELIEF-4);
                if(launch==null || Math.abs(launch.getY()-middle.getY())>20) continue;
                return Optional.of(new GenerationStub(middle,pieces->{
                    pieces.addPiece(new Site(middle,front,seed,false));
                    pieces.addPiece(new Site(launch,front,seed,true));
                }));
            }
        }
        return Optional.empty();
    }
    /** Average ground of a rectangle, or null if it is wet or steep. Looks from the middle outwards, because most places fail early. */
    private static BlockPos level(IntBinaryOperator land,int x,int z,int nx,int nz,int dx,int dz,int sea,int relief) {
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE,sum=0,w=2*nx+1,n=w*(2*nz+1);
        for(int i=0;i<n;i++) {
            int k=(i+n/2)%n,y=land.applyAsInt(x+(k%w-nx)*dx,z+(k/w-nz)*dz);
            low=Math.min(low,y);high=Math.max(high,y);sum+=y;
            if(low<sea || high-low>relief) return null;
        }
        return new BlockPos(x,Math.round((float)sum/n),z);
    }

    static final class Site extends StructurePiece {
        final BlockPos middle;
        final Direction front;
        final long seed;
        /** The place of the mortars, not of the visitors. */
        final boolean launch;
        private Grounds plan;
        Site(BlockPos middle,Direction front,long seed,boolean launch) {
            super(Fair.VENUE_PIECE.get(),0,area(new Grounds.Frame(middle,front),launch));
            this.middle=middle;this.front=front;this.seed=seed;this.launch=launch;
        }
        Site(CompoundTag t) {
            super(Fair.VENUE_PIECE.get(),t);
            middle=BlockPos.of(t.getLong("Middle"));
            front=Direction.from2DDataValue(t.getInt("Front"));
            seed=t.getLong("Seed");
            launch=t.getBoolean("Launch");
        }
        private static BoundingBox area(Grounds.Frame f,boolean launch) {
            if(launch) return BoundingBox.fromCorners(f.at(-Grounds.WIDE,0,-Grounds.DEEP),f.at(Grounds.WIDE,14,Grounds.DEEP));
            return BoundingBox.fromCorners(f.at(Grounds.LEFT,0,Grounds.FRONT),f.at(Grounds.RIGHT,14,Grounds.BACK));
        }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag t) {
            t.putLong("Middle",middle.asLong());
            t.putInt("Front",front.get2DDataValue());
            t.putLong("Seed",seed);
            t.putBoolean("Launch",launch);
        }
        Grounds.Frame frame() { return new Grounds.Frame(middle,front); }
        private synchronized Grounds plan() {
            if(plan==null) { plan=new Grounds();if(launch) plan.launchSite(frame());else plan.venue(frame(),RandomSource.create(seed)); }
            return plan;
        }
        @Override public void postProcess(WorldGenLevel l,StructureManager m,ChunkGenerator g,RandomSource r,BoundingBox box,ChunkPos chunk,BlockPos pivot) {
            var f=frame();
            var p=new BlockPos.MutableBlockPos();
            var side=f.front().getClockWise();
            var deep=f.front().getOpposite();
            for(int x=Math.max(box.minX(),boundingBox.minX());x<=Math.min(box.maxX(),boundingBox.maxX());x++)
                for(int z=Math.max(box.minZ(),boundingBox.minZ());z<=Math.min(box.maxZ(),boundingBox.maxZ());z++) {
                    int dx=x-middle.getX(),dz=z-middle.getZ();
                    int u=dx*side.getStepX()+dz*side.getStepZ(),v=dx*deep.getStepX()+dz*deep.getStepZ();
                    // Trees and hills go, from the top down so that nothing is left hanging.
                    int top=Math.max(l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z),middle.getY()+6);
                    for(int y=top;y>=middle.getY();y--) if(!l.isEmptyBlock(p.set(x,y,z))) l.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                    l.setBlock(p.set(x,middle.getY()-1,z),launch?Grounds.bare(r):Grounds.floor(u,v,r),2);
                    for(int y=middle.getY()-2;y>middle.getY()-14 && y>l.getMinBuildHeight();y--) {
                        var s=l.getBlockState(p.set(x,y,z));
                        if(!s.canBeReplaced() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && s.getFluidState().isEmpty() && !s.is(Blocks.SNOW) && y<middle.getY()-3) break;
                        l.setBlock(p,Blocks.DIRT.defaultBlockState(),2);
                    }
                }
            // Trees of this chunk also reach into the neighbours, which may be finished already.
            for(int x=Math.max(box.minX()-8,boundingBox.minX());x<=Math.min(box.maxX()+8,boundingBox.maxX());x++)
                for(int z=Math.max(box.minZ()-8,boundingBox.minZ());z<=Math.min(box.maxZ()+8,boundingBox.maxZ());z++) {
                    if(x>=box.minX() && x<=box.maxX() && z>=box.minZ() && z<=box.maxZ()) continue;
                    for(int y=l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);y>=middle.getY();y--) {
                        var s=l.getBlockState(p.set(x,y,z));
                        if(s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) && !s.is(Blocks.SPRUCE_LOG) || s.is(Blocks.VINE) || s.is(Blocks.BEE_NEST)) l.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                    }
                }
            plan().build(l,box,r);
        }
    }
}
