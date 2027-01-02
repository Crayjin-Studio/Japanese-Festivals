package net.japanesefestivals;

import java.util.*;
import java.util.function.*;
import net.minecraft.Util;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pools.*;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/**
 * Lays out the streets and houses of a large village. The rules are those of the game, piece by piece. The game cuts every piece out of one shape,
 * which takes longer with each house until a large village holds up the world for a minute. Here the boxes are simply kept in a list.
 */
final class Streets {
    /** Room for pieces: everything inside the bounds that no other piece has taken. */
    private record Room(BoundingBox bounds,List<BoundingBox> taken) {
        boolean free(BoundingBox b) {
            if(b.minX()<bounds.minX() || b.maxX()>bounds.maxX() || b.minY()<bounds.minY() || b.maxY()>bounds.maxY() || b.minZ()<bounds.minZ() || b.maxZ()>bounds.maxZ()) return false;
            for(var t:taken) if(t.intersects(b)) return false;
            return true;
        }
    }
    /** The plan is the box that the village was laid out with. The piece itself may stand a little higher or lower. */
    private record Next(PoolElementStructurePiece piece,BoundingBox plan,Room room,int depth) { }

    private final Structure.GenerationContext c;
    private final Registry<StructureTemplatePool> pools;
    private final int depth;
    private final BiPredicate<BoundingBox,Boolean> allowed;
    private final IntBinaryOperator rough,exact;
    /** Ends of every piece in each direction, which the game would read anew each time. */
    private final Map<StructurePoolElement,Map<Rotation,List<StructureBlockInfo>>> ends;
    private final long seed;
    /** Every piece throws its own dice, so that a change in one corner of the village does not upset the others. */
    private RandomSource dice;
    private final List<StructurePiece> pieces=new ArrayList<>();
    private final SequencedPriorityIterator<Next> next=new SequencedPriorityIterator<>();
    private Streets(Structure.GenerationContext c,int depth,long seed,Map<StructurePoolElement,Map<Rotation,List<StructureBlockInfo>>> ends,IntBinaryOperator rough,IntBinaryOperator exact,BiPredicate<BoundingBox,Boolean> allowed) {
        this.c=c;this.depth=depth;this.seed=seed;this.ends=ends;this.rough=rough;this.exact=exact;dice=RandomSource.create(seed);this.allowed=allowed;
        pools=c.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
    }

    /** One village around a place. Rough heights decide what fits, and exact ones, which take long to find, only where a piece really stands. Whoever asks may forbid a piece by where it stands, and learns whether it is a house or a street. Empty if nothing stands there. */
    static List<StructurePiece> lay(Structure.GenerationContext c,ResourceLocation start,BlockPos middle,int depth,int reach,long seed,Map<StructurePoolElement,Map<Rotation,List<StructureBlockInfo>>> ends,IntBinaryOperator rough,IntBinaryOperator exact,BiPredicate<BoundingBox,Boolean> allowed) {
        var s=new Streets(c,depth,seed,ends,rough,exact,allowed);
        var pool=s.pools.get(start);
        if(pool==null) return List.of();
        var turn=Rotation.getRandom(s.dice);
        var element=pool.getRandomTemplate(s.dice);
        if(element==EmptyPoolElement.INSTANCE) return List.of();
        var first=new PoolElementStructurePiece(c.structureTemplateManager(),element,middle,element.getGroundLevelDelta(),turn,element.getBoundingBox(c.structureTemplateManager(),middle,turn),JigsawStructure.DEFAULT_LIQUID_SETTINGS);
        var box=first.getBoundingBox();
        int x=(box.minX()+box.maxX())/2,z=(box.minZ()+box.maxZ())/2,y=rough.applyAsInt(x,z),shift=exact.applyAsInt(x,z)-y;
        first.move(0,y-box.minY()-first.getGroundLevelDelta(),0);
        var plan=first.getBoundingBox();
        first.move(0,shift,0);
        s.pieces.add(first);
        var land=c.heightAccessor();
        var room=new Room(new BoundingBox(x-reach,Math.max(y-reach,land.getMinBuildHeight()),z-reach,x+reach,Math.min(y+reach,land.getMaxBuildHeight()-1),z+reach),new ArrayList<>(List.of(plan)));
        s.grow(new Next(first,plan,room,0));
        while(s.next.hasNext()) s.grow(s.next.next());
        return s.pieces;
    }
    private StructureTemplatePool pool(StructureBlockInfo jigsaw) { return pools.get(ResourceLocation.parse(jigsaw.nbt().getString("pool"))); }
    private static boolean rigid(StructurePoolElement e) { return e.getProjection()==StructureTemplatePool.Projection.RIGID; }
    private static Direction front(StructureBlockInfo jigsaw) { return JigsawBlock.getFrontFacing(jigsaw.state()); }

    private void grow(Next from) {
        var piece=from.piece;
        var box=piece.getBoundingBox();
        Room inner=null;
        dice=RandomSource.create(Mth.getSeed(box.minX(),pieces.size()>1?from.depth:0,box.minZ())^seed);
        for(var jigsaw:piece.getElement().getShuffledJigsawBlocks(c.structureTemplateManager(),piece.getPosition(),piece.getRotation(),dice)) {
            var pool=pool(jigsaw);
            if(pool==null) continue;
            var fallback=pool.getFallback().value();
            var to=jigsaw.pos().relative(front(jigsaw));
            var room=from.room;
            if(box.isInside(to)) {
                if(inner==null) inner=new Room(from.plan,new ArrayList<>());
                room=inner;
            }
            var choice=new ArrayList<StructurePoolElement>();
            if(from.depth!=depth) choice.addAll(pool.getShuffledTemplates(dice));
            choice.addAll(fallback.getShuffledTemplates(dice));
            for(var element:choice) if(element==EmptyPoolElement.INSTANCE || join(from,jigsaw,to,element,room)) break;
        }
    }
    /** Puts one piece at a jigsaw block in the first way that fits. */
    private boolean join(Next from,StructureBlockInfo jigsaw,BlockPos to,StructurePoolElement element,Room room) {
        var templates=c.structureTemplateManager();
        var piece=from.piece;
        boolean fixed=rigid(piece.getElement()),house=rigid(element);
        int low=piece.getBoundingBox().minY(),up=jigsaw.pos().getY()-low,x=jigsaw.pos().getX(),z=jigsaw.pos().getZ();
        for(var turn:Rotation.getShuffled(dice)) {
            var ends=new ArrayList<>(this.ends.computeIfAbsent(element,k->new EnumMap<>(Rotation.class)).computeIfAbsent(turn,k->List.copyOf(element.getShuffledJigsawBlocks(templates,BlockPos.ZERO,turn,RandomSource.create(7)))));
            Util.shuffle(ends,dice);
            int high=-1;
            for(var end:ends) {
                if(!JigsawBlock.canAttach(jigsaw,end)) continue;
                if(high<0) high=inside(element.getBoundingBox(templates,BlockPos.ZERO,turn),ends);
                var corner=to.subtract(end.pos());
                var box=element.getBoundingBox(templates,corner,turn);
                // Heights take long to find, so the plan decides first.
                if(box.minX()<room.bounds.minX() || box.maxX()>room.bounds.maxX() || box.minZ()<room.bounds.minZ() || box.maxZ()>room.bounds.maxZ() || !allowed.test(box,house)) continue;
                int rise=up-end.pos().getY()+front(jigsaw).getStepY(),bottom=fixed && house?from.plan.minY()+rise:rough.applyAsInt(x,z)-end.pos().getY(),move=bottom-box.minY();
                box=box.moved(0,move,0);
                if(high>0) box=BoundingBox.encapsulatingBoxes(List.of(box,new BoundingBox(box.minX(),box.minY(),box.minZ(),box.minX(),box.minY()+Math.max(high+1,box.maxY()-box.minY()),box.minZ()))).orElseThrow();
                if(!room.free(box)) continue;
                room.taken.add(box);
                int real=fixed && house?low+rise:exact.applyAsInt(x,z)-end.pos().getY(),shift=real-bottom;
                int floor=piece.getGroundLevelDelta(),own=house?floor-rise:element.getGroundLevelDelta();
                var child=new PoolElementStructurePiece(templates,element,corner.offset(0,move+shift,0),own,turn,box.moved(0,shift,0),JigsawStructure.DEFAULT_LIQUID_SETTINGS);
                int level=fixed?low+up:(house?0:rise/2)+real+end.pos().getY();
                piece.addJunction(new JigsawJunction(to.getX(),level-up+floor,to.getZ(),rise,element.getProjection()));
                child.addJunction(new JigsawJunction(jigsaw.pos().getX(),level-end.pos().getY()+own,jigsaw.pos().getZ(),-rise,piece.getElement().getProjection()));
                pieces.add(child);
                // Whatever stands inside this piece shares the room of the piece that it came from.
                if(from.depth+1<=depth) next.add(new Next(child,box,room,from.depth+1),jigsaw.nbt().getInt("placement_priority"));
                return true;
            }
        }
        return false;
    }
    /** Height that the things inside a low piece may need. */
    private int inside(BoundingBox box,List<StructureBlockInfo> ends) {
        int high=0;
        if(box.getYSpan()<=16) for(var end:ends) if(box.isInside(end.pos().relative(front(end)))) {
            var pool=pool(end);
            if(pool!=null) high=Math.max(high,Math.max(pool.getMaxSize(c.structureTemplateManager()),pool.getFallback().value().getMaxSize(c.structureTemplateManager())));
        }
        return high;
    }
}
