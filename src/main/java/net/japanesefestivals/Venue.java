package net.japanesefestivals;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.util.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/** The visitors' ground of a large firework festival, or its launch site far behind it. {@link Spots} decides where they are. */
final class Venue extends Structure {
    static final MapCodec<Venue> CODEC=RecordCodecBuilder.mapCodec(i->i.group(settingsCodec(i),Codec.BOOL.optionalFieldOf("launch_site",false).forGetter(v->v.launch)).apply(i,Venue::new));
    static final ResourceKey<Structure> KEY=key("fireworks_venue"),LAUNCH=key("launch_site");
    static final ResourceKey<StructureSet> SET=ResourceKey.create(Registries.STRUCTURE_SET,KEY.location());
    static final ResourceKey<LootTable> STORES=ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.fromNamespaceAndPath(Festivals.ID,"chests/launch_stores"));
    private static ResourceKey<Structure> key(String name) { return ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath(Festivals.ID,name)); }

    final boolean launch;
    private Venue(StructureSettings settings,boolean launch) { super(settings);this.launch=launch; }
    @Override public StructureType<?> type() { return Fair.VENUE.get(); }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        var set=c.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(SET);
        if(set==null || !(set.placement() instanceof Spots spots)) return Optional.empty();
        var lay=spots.lay(c.randomState(),c.biomeSource(),c.seed(),Math.floorDiv(c.chunkPos().x,spots.spacing()),Math.floorDiv(c.chunkPos().z,spots.spacing()));
        if(lay==null || !lay.chunk(launch).equals(c.chunkPos())) return Optional.empty();
        var f=new Grounds.Frame(new BlockPos(launch?lay.launchX():lay.x(),0,launch?lay.launchZ():lay.z()),lay.front());
        // Middle height of the real terrain. A cave that opens to the sky does not count for more than one of many places.
        var heights=new int[25];
        int n=0,sea=c.chunkGenerator().getSeaLevel();
        for(int i=-2;i<=2;i++) for(int j=-2;j<=2;j++) {
            var p=launch?f.at(i*lay.wide()/2,0,j*Grounds.DEEP/2):f.at(i*Grounds.RIGHT/2,0,j<0?j*-Grounds.FRONT/2:j*Grounds.BACK/2);
            heights[n++]=c.chunkGenerator().getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,c.heightAccessor(),c.randomState());
        }
        Arrays.sort(heights);
        var middle=f.origin().atY(Math.max(sea+1,heights[12]));
        long seed=c.random().nextLong();
        return Optional.of(new GenerationStub(middle,pieces->pieces.addPiece(new Site(middle,lay.front(),seed,launch,lay.wide()))));
    }

    static final class Site extends StructurePiece implements PieceBeardifierModifier {
        /** How far the land beside the ground is evened out, and how far the open field in front of the seats goes. */
        static final int MARGIN=20,FIELD=112;
        final BlockPos middle;
        final Direction front;
        final long seed;
        /** The place of the mortars, not of the visitors. */
        final boolean launch;
        /** Version 0.8.0 had smaller grounds. Those that are only half there stay as they are. */
        final boolean old;
        /** Half the width of the launch site that belongs to this festival. Those of version 0.8.1 are finished and used as they were planned. */
        final int wide;
        /** Laid out by {@link Fairground}. Those of earlier versions go on as they were begun. */
        final boolean fresh;
        private Grounds plan;
        Site(BlockPos middle,Direction front,long seed,boolean launch,int wide) {
            super(Fair.VENUE_PIECE.get(),0,area(new Grounds.Frame(middle,front),launch,wide));
            this.wide=wide;this.middle=middle;this.front=front;this.seed=seed;this.launch=launch;old=false;fresh=!launch;
        }
        Site(CompoundTag t) {
            super(Fair.VENUE_PIECE.get(),t);
            middle=BlockPos.of(t.getLong("Middle"));
            front=Direction.from2DDataValue(t.getInt("Front"));
            seed=t.getLong("Seed");
            launch=t.getBoolean("Launch");
            old=t.getInt("Plan")<2;
            fresh=t.getInt("Plan")>3;
            wide=t.getInt("Plan")<3?Grounds.NARROW:Grounds.WIDE;
        }
        private static BoundingBox area(Grounds.Frame f,boolean launch,int wide) {
            if(launch) return BoundingBox.fromCorners(f.at(-wide-MARGIN,-16,-Grounds.DEEP-MARGIN),f.at(wide+MARGIN,24,Grounds.DEEP+MARGIN));
            return BoundingBox.fromCorners(f.at(Grounds.LEFT-MARGIN,-16,Grounds.FRONT-MARGIN),f.at(Grounds.RIGHT+MARGIN,24,FIELD));
        }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext c,CompoundTag t) {
            t.putLong("Middle",middle.asLong());
            t.putInt("Front",front.get2DDataValue());
            t.putLong("Seed",seed);
            t.putBoolean("Launch",launch);
            t.putInt("Plan",old?1:fresh?4:wide==Grounds.NARROW?2:3);
        }
        Grounds.Frame frame() { return new Grounds.Frame(middle,front); }
        synchronized Grounds plan() {
            if(plan==null) {
                if(launch) { var site=new Grounds();site.launchSite(frame(),wide);plan=site; }
                else if(fresh) plan=new Fairground(frame(),seed);
                else { var site=new Earlier();site.venue(frame(),RandomSource.create(seed));plan=site; }
            }
            return plan;
        }
        // The terrain is shaped for the level part only.
        @Override public BoundingBox getBeardifierBox() {
            var f=frame();
            return launch?BoundingBox.fromCorners(f.at(-wide,0,-Grounds.DEEP),f.at(wide,14,Grounds.DEEP)):BoundingBox.fromCorners(f.at(Grounds.LEFT,0,Grounds.FRONT),f.at(Grounds.RIGHT,14,Grounds.BACK));
        }
        @Override public TerrainAdjustment getTerrainAdjustment() { return old?TerrainAdjustment.NONE:TerrainAdjustment.BEARD_THIN; }
        @Override public int getGroundLevelDelta() { return 0; }

        @Override public void postProcess(WorldGenLevel l,StructureManager m,ChunkGenerator g,RandomSource r,BoundingBox box,ChunkPos chunk,BlockPos pivot) {
            if(old) return;
            var land=new Gardener(l,this);
            for(int x=Math.max(box.minX(),boundingBox.minX());x<=Math.min(box.maxX(),boundingBox.maxX());x++)
                for(int z=Math.max(box.minZ(),boundingBox.minZ());z<=Math.min(box.maxZ(),boundingBox.maxZ());z++) land.shape(x,z);
            plan().build(l,box,r);
        }
    }
}
