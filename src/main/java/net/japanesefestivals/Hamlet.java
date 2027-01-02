package net.japanesefestivals;

import com.mojang.serialization.MapCodec;
import com.mojang.datafixers.util.Either;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.tags.*;
import net.minecraft.util.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.*;
import net.minecraft.world.level.levelgen.structure.pools.*;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

/**
 * The village in front of a fireworks venue, one of those of the game but a good deal larger, with a road under lanterns from its square to the entrance.
 * It is a structure of its own, because the venue and the village together reach farther than one structure may.
 */
final class Hamlet extends Structure {
    static final MapCodec<Hamlet> CODEC=simpleCodec(Hamlet::new);
    /** How many pieces may follow each other, and how far they go. Villages of the game stop at 6 and 80. */
    private static final int DEPTH=11,REACH=110,TRIES=7,PLENTY=46;
    private Hamlet(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return Fair.HAMLET.get(); }

    private static String style(Holder<Biome> biome,BlockPos at) {
        if(biome.is(BiomeTags.HAS_VILLAGE_DESERT)) return "desert";
        if(biome.is(BiomeTags.HAS_VILLAGE_SAVANNA) || biome.is(BiomeTags.IS_SAVANNA)) return "savanna";
        if(biome.is(BiomeTags.HAS_VILLAGE_SNOWY) || biome.value().coldEnoughToSnow(at)) return "snowy";
        return biome.is(BiomeTags.HAS_VILLAGE_TAIGA) || biome.is(BiomeTags.IS_TAIGA)?"taiga":"plains";
    }
    /** Streets follow the land, houses do not. */
    private static boolean street(StructurePiece piece) { return piece instanceof PoolElementStructurePiece p && p.getElement().getProjection()==StructureTemplatePool.Projection.TERRAIN_MATCHING; }
    private static boolean house(StructurePiece piece) { var b=piece.getBoundingBox();return !street(piece) && Math.min(b.getXSpan(),b.getZSpan())>4 && b.getYSpan()>3; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var set=c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(Venue.SET);
        if(set==null || !(set.placement() instanceof Spots spots)) return Optional.empty();
        var lay=spots.lay(c.randomState(),c.biomeSource(),c.seed(),Math.floorDiv(c.chunkPos().x,spots.spacing()),Math.floorDiv(c.chunkPos().z,spots.spacing()));
        if(lay==null) return Optional.empty();
        var middle=spots.village(c.randomState(),c.biomeSource(),c.seed(),lay);
        if(!new ChunkPos(middle).equals(c.chunkPos())) return Optional.empty();
        int y=ground(c,middle.getX(),middle.getZ());
        var biome=c.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(middle.getX()),QuartPos.fromBlock(y),QuartPos.fromBlock(middle.getZ()),c.randomState().sampler());
        var pool=c.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).getHolder(ResourceKey.create(Registries.TEMPLATE_POOL,ResourceLocation.withDefaultNamespace("village/"+style(biome,middle.atY(y))+"/town_centers")));
        if(pool.isEmpty()) return Optional.empty();

        // The road comes first: nothing may stand in its way.
        var venue=new Grounds.Frame(new BlockPos(lay.x(),0,lay.z()),lay.front());
        var way=way(c,venue,middle);
        BlockPos a=venue.at(Grounds.LEFT-Venue.Site.MARGIN-2,0,Grounds.FRONT-Venue.Site.MARGIN-2),b=venue.at(Grounds.RIGHT+Venue.Site.MARGIN+2,0,Venue.Site.FIELD);
        int x0=Math.min(a.getX(),b.getX()),x1=Math.max(a.getX(),b.getX()),z0=Math.min(a.getZ(),b.getZ()),z1=Math.max(a.getZ(),b.getZ());

        GenerationStub best=null;
        List<StructurePiece> most=List.of();
        int houses=0;
        for(int n=0;n<TRIES && houses<PLENTY;n++) {
            var stub=JigsawPlacement.addPieces(c,pool.get(),Optional.empty(),DEPTH,middle,true,Optional.of(Heightmap.Types.WORLD_SURFACE_WG),REACH,PoolAliasLookup.EMPTY,JigsawStructure.DEFAULT_DIMENSION_PADDING,JigsawStructure.DEFAULT_LIQUID_SETTINGS);
            if(stub.isEmpty()) continue;
            var all=stub.get().getPiecesBuilder().build().pieces();
            // Nobody would come to an abandoned one.
            if(all.isEmpty() || all.getFirst().toString().contains("zombie")) continue;
            var gone=new ArrayList<BoundingBox>();
            var left=new ArrayList<StructurePiece>();
            for(var piece:all) {
                var box=piece.getBoundingBox();
                boolean wrong=box.intersects(x0,z0,x1,z1) && piece!=all.getFirst();
                if(!street(piece) && piece!=all.getFirst()) for(var p:way) wrong|=box.intersects(p.getX()-4,p.getZ()-4,p.getX()+4,p.getZ()+4);
                if(wrong) gone.add(box);else left.add(piece);
            }
            // People and animals of a house that is not there, and streets that no longer lead anywhere
            left.removeIf(piece->{ var at=piece.getBoundingBox().getCenter();return gone.stream().anyMatch(box->box.isInside(at)); });
            var joined=new LinkedHashSet<StructurePiece>(List.of(all.getFirst()));
            var open=new ArrayDeque<>(joined);
            while(!open.isEmpty()) {
                var near=open.remove().getBoundingBox().inflatedBy(1);
                for(var piece:left) if(near.intersects(piece.getBoundingBox()) && joined.add(piece)) open.add(piece);
            }
            int count=(int)joined.stream().filter(Hamlet::house).count();
            if(count<=houses) continue;
            houses=count;best=stub.get();
            most=all.stream().filter(joined::contains).toList();
        }
        if(best==null) return Optional.empty();
        var pieces=new StructurePiecesBuilder();
        most.forEach(pieces::addPiece);
        pieces.addPiece(new Road(way,c.random().nextLong()));
        return Optional.of(new GenerationStub(best.position(),Either.right(pieces)));
    }
    private static int ground(GenerationContext c,int x,int z) { return c.chunkGenerator().getFirstFreeHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,c.heightAccessor(),c.randomState()); }
    /** From the gate to the square in a gentle curve. */
    private static List<BlockPos> way(GenerationContext c,Grounds.Frame venue,BlockPos middle) {
        var side=venue.front().getClockWise();
        int across=(middle.getX()-venue.origin().getX())*side.getStepX()+(middle.getZ()-venue.origin().getZ())*side.getStepZ();
        int far=(middle.getX()-venue.origin().getX())*venue.front().getStepX()+(middle.getZ()-venue.origin().getZ())*venue.front().getStepZ();
        int from=-Grounds.FRONT+Venue.Site.MARGIN,steps=Math.max(2,(far-from)/5);
        var way=new ArrayList<BlockPos>();
        for(int i=0;i<=steps;i++) {
            double t=i/(double)steps;
            var p=venue.at((int)Math.round(across*t*t*(3-2*t)+2.5*Math.sin(t*Math.PI*2)),0,-(int)Math.round(Mth.lerp(t,from,far)));
            way.add(p.atY(ground(c,p.getX(),p.getZ())));
        }
        // No steps, holes or humps: every place takes the height between its neighbours, but for both ends.
        for(int turn=0;turn<6;turn++) {
            var last=List.copyOf(way);
            for(int i=1;i<way.size()-1;i++) {
                int[] near={last.get(i-1).getY(),last.get(i).getY(),last.get(i+1).getY()};
                if(turn<2) Arrays.sort(near);else near[1]=Math.round((near[0]+near[1]+near[2])/3f);
                way.set(i,last.get(i).atY(near[1]));
            }
        }
        return way;
    }

    /** The way from the village to the gate of the venue, with lanterns and flags beside it. */
    static final class Road extends StructurePiece {
        private final List<BlockPos> way;
        private final long seed;
        Road(List<BlockPos> way,long seed) {
            super(Fair.ROAD_PIECE.get(),0,area(way));
            this.way=way;this.seed=seed;
        }
        Road(CompoundTag t) {
            super(Fair.ROAD_PIECE.get(),t);
            way=Arrays.stream(t.getLongArray("Way")).mapToObj(BlockPos::of).toList();
            seed=t.getLong("Seed");
        }
        private static BoundingBox area(List<BlockPos> way) { return BoundingBox.encapsulatingPositions(way).orElseThrow().inflatedBy(7); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag t) {
            t.putLongArray("Way",way.stream().mapToLong(BlockPos::asLong).toArray());
            t.putLong("Seed",seed);
        }
        /** Land that a road may go over. Roofs and crops are not. */
        private static boolean land(BlockState s) {
            return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.SANDSTONE) || s.is(Blocks.SNOW_BLOCK) || s.is(BlockTags.ICE) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.CLAY);
        }
        /** The first free block above the land, or the lowest number where a house stands. */
        private static int surface(WorldGenLevel l,int x,int z) {
            var p=new BlockPos.MutableBlockPos();
            int y=l.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
            for(;y>l.getMinBuildHeight()+1;y--) {
                var s=l.getBlockState(p.set(x,y-1,z));
                if(land(s) || s.is(Blocks.WATER)) return y;
                if(!s.isAir() && !s.canBeReplaced() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.is(BlockTags.FLOWERS)) return Integer.MIN_VALUE;
            }
            return Integer.MIN_VALUE;
        }
        @Override public void postProcess(WorldGenLevel l,StructureManager m,ChunkGenerator g,RandomSource r,BoundingBox box,ChunkPos chunk,BlockPos pivot) {
            for(int x=Math.max(box.minX(),boundingBox.minX());x<=Math.min(box.maxX(),boundingBox.maxX());x++) for(int z=Math.max(box.minZ(),boundingBox.minZ());z<=Math.min(box.maxZ(),boundingBox.maxZ());z++) {
                double off=1e9,level=0;
                for(int i=1;i<way.size();i++) {
                    BlockPos a=way.get(i-1),b=way.get(i);
                    double dx=b.getX()-a.getX(),dz=b.getZ()-a.getZ(),t=Mth.clamp(((x-a.getX())*dx+(z-a.getZ())*dz)/Math.max(1,dx*dx+dz*dz),0,1);
                    double here=Math.hypot(x-a.getX()-t*dx,z-a.getZ()-t*dz);
                    if(here<off) { off=here;level=Mth.lerp(t,a.getY(),b.getY()); }
                }
                var dice=RandomSource.create(Mth.getSeed(x,0,z));
                double edge=off-2.6-.5*Math.sin(x*.7+z*.3)-.3*dice.nextDouble();
                if(edge>3.5) continue;
                int land=surface(l,x,z);
                if(land==Integer.MIN_VALUE) continue;
                // Level across, with a soft shoulder on both sides
                boolean road=edge<=0,wet=l.getBlockState(new BlockPos(x,land-1,z)).is(Blocks.WATER) || l.getBlockState(new BlockPos(x,land-1,z)).is(BlockTags.ICE);
                if(!road && wet) continue;
                int y=(int)Math.round(road?level:Mth.lerp(edge/3.5,level,land));
                if(wet) y=Math.max(y,land);
                if(!road && y==land) continue;
                var p=new BlockPos(x,y-1,z);
                for(int k=Math.max(land,y+4);k>=y;k--) if(!l.isEmptyBlock(p.atY(k))) l.setBlock(p.atY(k),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
                var skin=l.getBlockState(new BlockPos(x,land-1,z));
                l.setBlock(p,road?(wet?Blocks.SPRUCE_PLANKS:dice.nextInt(9)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState():skin.is(BlockTags.DIRT) || skin.is(BlockTags.SAND) && y<=land?skin:Blocks.GRASS_BLOCK.defaultBlockState(),Block.UPDATE_CLIENTS);
                if(!wet) for(int k=y-2;k>y-14 && !l.getBlockState(p.atY(k)).isSolidRender(l,p.atY(k));k--) l.setBlock(p.atY(k),Blocks.DIRT.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            // Lanterns on both sides with flags between them
            var theme=RandomSource.create(seed);
            String[] light=List.of(new String[]{"red_festival_lantern","white_festival_lantern"},new String[]{"yellow_festival_lantern","red_festival_lantern"},new String[]{"white_festival_lantern","white_festival_lantern"}).get(theme.nextInt(3));
            for(int i=1;i<way.size()-2;i++) {
                BlockPos a=way.get(i-1),b=way.get(i+1),c=way.get(i);
                double dx=b.getX()-a.getX(),dz=b.getZ()-a.getZ(),long1=Math.max(1,Math.hypot(dx,dz));
                var front=Direction.getNearest(-dx,0,-dz);
                for(int side=-1;side<=1;side+=2) {
                    int x=(int)Math.round(c.getX()-side*4.3*dz/long1),z=(int)Math.round(c.getZ()+side*4.3*dx/long1);
                    if(!box.isInside(new BlockPos(x,c.getY(),z)) || x<boundingBox.minX() || x>boundingBox.maxX()) continue;
                    int y=surface(l,x,z);
                    if(y==Integer.MIN_VALUE || l.getBlockState(new BlockPos(x,y-1,z)).is(Blocks.WATER)) continue;
                    var p=new BlockPos(x,y,z);
                    boolean clear=true;
                    for(int k=0;k<4;k++) clear&=l.getBlockState(p.above(k)).canBeReplaced() || l.getBlockState(p.above(k)).is(BlockTags.FLOWERS);
                    if(!clear) continue;
                    if(i%2==1) {
                        for(int k=0;k<3;k++) l.setBlock(p.above(k),Grounds.state("festival_pole",front),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                        l.setBlock(p.above(3),Grounds.state("lantern_pole",front),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                    } else if((i+side)%4!=0) for(var half:DoubleBlockHalf.values())
                        l.setBlock(half==DoubleBlockHalf.UPPER?p.above():p,Grounds.state(i%4==0?"fireworks_nobori":"stalls_nobori",front).setValue(Decor.Nobori.HALF,half),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                    else l.setBlock(p,Grounds.state(light[theme.nextInt(2)],front),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                }
            }
            // People on their way to the festival and back
            for(int n=0;n<16;n++) {
                int from=theme.nextInt(way.size()-4),to=Math.min(way.size()-1,from+4+theme.nextInt(way.size()-4));
                int look=theme.nextInt();
                if(!box.isInside(way.get(from))) continue;
                var path=new ArrayList<BlockPos>();
                for(int i=from;i<=to;i+=2) path.add(way.get(i));
                if(path.size()>1) Guest.arrive(l,Guest.Visit.walk(path,1.5f),look);
            }
        }
    }
}
