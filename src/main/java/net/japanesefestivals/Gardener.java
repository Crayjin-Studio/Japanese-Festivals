package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Prepares the land of a venue. {@link #shape} levels it while a chunk is made. Trees, lakes and boulders of the neighbours may still reach into it after that,
 * so {@link #tidy} looks over every chunk once more when everything around it is there.
 */
final class Gardener {
    private final LevelAccessor l;
    private final Venue.Site site;
    private final int ground;
    private final BlockPos.MutableBlockPos p=new BlockPos.MutableBlockPos();
    Gardener(LevelAccessor l,Venue.Site site) { this.l=l;this.site=site;ground=site.middle.getY(); }

    // ---- what belongs where ----

    private int across(int x,int z) { var side=site.front.getClockWise();return (x-site.middle.getX())*side.getStepX()+(z-site.middle.getZ())*side.getStepZ(); }
    private int deep(int x,int z) { var back=site.front.getOpposite();return (x-site.middle.getX())*back.getStepX()+(z-site.middle.getZ())*back.getStepZ(); }
    /** Distance from the level ground. 0 is on it. */
    private int off(int x,int z) {
        int u=across(x,z),v=deep(x,z);
        return site.launch?Math.max(Math.max(Math.abs(u)-site.wide,Math.abs(v)-Grounds.DEEP),0):Math.max(Math.max(Math.abs(u)-Grounds.RIGHT,Math.max(Grounds.FRONT-v,v-Grounds.BACK)),0);
    }
    /** No trees grow on the grounds, right beside them, or in the field that the visitors look over. */
    private boolean bare(int x,int z) {
        int u=across(x,z),v=deep(x,z);
        return off(x,z)<Venue.Site.MARGIN || !site.launch && v>0 && v<=Venue.Site.FIELD && Math.abs(u)<=Grounds.RIGHT-(v-Grounds.BACK)/3;
    }
    private static boolean wood(BlockState s) { return s.is(BlockTags.LOGS); }
    private static boolean leaf(BlockState s) { return s.is(BlockTags.LEAVES) || s.is(Blocks.VINE) || s.is(Blocks.BEE_NEST) || s.is(Blocks.COCOA) || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MOSS_CARPET); }
    /** Solid land, as against everything that grows, flows or lies about on it. */
    private boolean earth(BlockState s,int x,int y,int z) {
        return !s.isAir() && s.getFluidState().isEmpty() && !wood(s) && !leaf(s) && !s.canBeReplaced() && s.isCollisionShapeFullBlock(l,p.set(x,y,z)) && !boulder(s)
            && !s.is(Blocks.PUMPKIN) && !s.is(Blocks.MELON) && !s.is(Blocks.RED_MUSHROOM_BLOCK) && !s.is(Blocks.BROWN_MUSHROOM_BLOCK) && !s.is(Blocks.MUSHROOM_STEM);
    }
    private static boolean boulder(BlockState s) { return s.is(Blocks.MOSSY_COBBLESTONE); }
    /** The first free block above the land. */
    private int surface(int x,int z) {
        int y=l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
        while(y>l.getMinBuildHeight()+1 && !earth(l.getBlockState(p.set(x,y-1,z)),x,y-1,z)) y--;
        return y;
    }
    private void set(int x,int y,int z,BlockState s) { if(l.getBlockState(p.set(x,y,z))!=s) l.setBlock(p.set(x,y,z),s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE); }
    private static RandomSource dice(int x,int z) { return RandomSource.create(Mth.getSeed(x,0,z)); }
    /** What the land beside the ground is covered with. */
    private BlockState skin(int x,int y,int z) {
        for(int i=0;i<4;i++) {
            var s=l.getBlockState(p.set(x,y-1-i,z));
            if(s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT) || s.is(BlockTags.SAND)) return s.is(Blocks.GRASS_BLOCK)?Blocks.GRASS_BLOCK.defaultBlockState():s;
        }
        return Blocks.GRASS_BLOCK.defaultBlockState();
    }

    // ---- first pass ----

    /** Makes one column level, or part of the slope that leads down or up to the land around it. */
    void shape(int x,int z) {
        int off=off(x,z);
        if(off==0) {
            // Trees and hills go, from the top down so that nothing is left hanging.
            for(int y=Math.max(l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z),ground+6);y>=ground;y--) if(!l.isEmptyBlock(p.set(x,y,z))) set(x,y,z,Blocks.AIR.defaultBlockState());
            set(x,ground-1,z,site.launch?Grounds.bare(dice(x,z)):site.plan().floor(across(x,z),deep(x,z),dice(x,z)));
            fill(x,ground-2,z);
        } else {
            // What stands there goes with the first look at it. The crowns of trees farther out are left to the second pass.
            if(off<17 || bare(x,z) && off>=Venue.Site.MARGIN) for(int y=l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);y>ground-12;y--) {
                var s=l.getBlockState(p.set(x,y,z));
                if(wood(s) || leaf(s)) set(x,y,z,Blocks.AIR.defaultBlockState());
            }
            if(off<=Venue.Site.MARGIN) slope(x,z,off);
        }
    }
    /** Closes everything below down to firm land. */
    private void fill(int x,int from,int z) {
        for(int y=from;y>from-22 && y>l.getMinBuildHeight();y--) {
            if(y<from-1 && earth(l.getBlockState(p.set(x,y,z)),x,y,z)) return;
            set(x,y,z,Blocks.DIRT.defaultBlockState());
        }
    }
    private final Map<Integer,Integer> land=new HashMap<>();
    /** Height of the way to the gate, from the land as it was before anything grew there. */
    private double way(int deep) {
        double sum=0;
        for(int v=deep-4;v<=deep+4;v+=2) sum+=land.computeIfAbsent(v&~1,k->{
            var q=new Grounds.Frame(site.middle,site.front).at(0,0,k);
            var level=((ServerLevelAccessor)l).getLevel();
            return level.getChunkSource().getGenerator().getFirstFreeHeight(q.getX(),q.getZ(),Heightmap.Types.WORLD_SURFACE_WG,level,level.getChunkSource().randomState());
        });
        double f=Mth.clamp((Grounds.FRONT-deep)/(Venue.Site.MARGIN+1.),0,1);
        return Mth.lerp(f*f*(3-2*f),ground,sum/5);
    }
    private void slope(int x,int z,int off) {
        int natural=surface(x,z);
        // Wavy contours, so that nobody sees the rectangle behind them
        double wave=2.4*Math.sin(x*.19+1.7*Math.sin(z*.083))+2.4*Math.sin(z*.17+1.9*Math.sin(x*.071))+1.2*Math.sin((x+z)*.41);
        double f=Mth.clamp((off+wave*Math.min(1,Math.min(off/6.,(Venue.Site.MARGIN+1-off)/6.)))/(Venue.Site.MARGIN+1),0,1);
        int want=(int)Math.round(Mth.lerp(f*f*(3-2*f),ground,Mth.clamp(natural,ground-24,ground+24)));
        // The way that comes from the village is level across and has soft shoulders.
        double side=site.fresh && deep(x,z)<Grounds.FRONT?Math.abs(across(x,z))-2.7-.3*wave/3:9;
        boolean road=side<=0;
        if(side<4) want=(int)Math.round(Mth.lerp(Math.max(side,0)/4,way(deep(x,z)),want));
        var skin=skin(x,natural,z);
        for(int y=Math.max(l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z),want);y>=want;y--) {
            var s=l.getBlockState(p.set(x,y,z));
            // Grass and flowers may stay where nothing else changes.
            if(!s.isAir() && !wood(s) && !leaf(s) && (road || natural!=want || !s.getFluidState().isEmpty() || s.blocksMotion())) set(x,y,z,Blocks.AIR.defaultBlockState());
        }
        if(natural==want && !road) { heal(x,want-1,z,skin);return; }
        if(road) skin=(dice(x,z).nextInt(6)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState();
        set(x,want-1,z,skin);
        fill(x,want-2,z);
    }

    /** Earth that a tree has left behind, and bare stone, are covered again. */
    private void heal(int x,int y,int z,BlockState skin) {
        var s=l.getBlockState(p.set(x,y,z));
        if((s.is(Blocks.DIRT) || s.is(Blocks.GRAVEL) || s.is(BlockTags.BASE_STONE_OVERWORLD)) && !l.getBlockState(p.set(x,y+1,z)).blocksMotion() && l.getFluidState(p).isEmpty()) set(x,y,z,skin);
    }

    // ---- second pass ----

    /** Takes away what the neighbours of a finished chunk have left in it. Everything within one chunk of it has to be loaded. */
    static void tidy(ServerLevel l,Venue.Site site,ChunkPos chunk) { if(!site.old) new Gardener(l,site).tidy(chunk); }
    private static final int SIDE=48;
    private int x0,z0,low,high;
    private int index(int x,int y,int z) { return ((y-low)*SIDE+(z-z0))*SIDE+(x-x0); }

    private void tidy(ChunkPos chunk) {
        x0=chunk.getMinBlockX()-16;z0=chunk.getMinBlockZ()-16;
        low=ground-20;high=ground+20;
        boolean any=false;
        for(int x=chunk.getMinBlockX()-2;x<=chunk.getMaxBlockX()+2;x+=5) for(int z=chunk.getMinBlockZ()-2;z<=chunk.getMaxBlockZ()+2;z+=5) {
            if(off(x,z)<=Venue.Site.MARGIN+12 || bare(x,z)) any=true;
            high=Math.max(high,l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)+8);
        }
        if(!any) return;
        var plan=site.plan().blocks;
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++) for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
            int off=off(x,z);
            if(off==0) {
                for(int y=Math.max(l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z),ground);y>=ground;y--) if(!l.isEmptyBlock(p.set(x,y,z)) && !plan.containsKey(p)) set(x,y,z,Blocks.AIR.defaultBlockState());
                // A pond of the grounds goes down to its own bed.
                int firm=ground-1;
                while(plan.containsKey(p.set(x,firm,z)) && !plan.get(p).isCollisionShapeFullBlock(l,p)) firm--;
                if(firm<ground-1) { fill(x,firm-1,z);continue; }
                var floor=l.getBlockState(p.set(x,ground-1,z));
                if(!floor.isCollisionShapeFullBlock(l,p) && !floor.is(Blocks.DIRT_PATH) || floor.is(BlockTags.BASE_STONE_OVERWORLD) || !floor.getFluidState().isEmpty())
                    set(x,ground-1,z,site.launch?Grounds.bare(dice(x,z)):Blocks.GRASS_BLOCK.defaultBlockState());
                fill(x,ground-2,z);
            }
        }
        if(l instanceof ServerLevel world) for(var start:world.structureManager().startsForStructure(chunk,s->s instanceof Hamlet))
            for(var piece:start.getPieces()) if(!(piece instanceof Hamlet.Road) && piece.getBoundingBox().intersects(x0,z0,x0+SIDE,z0+SIDE)) homes.add(piece.getBoundingBox());
        ponds(chunk);
        trees(chunk);
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++) for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
            int off=off(x,z);
            if(off==0 || off>Venue.Site.MARGIN+8 && !bare(x,z) || housed(x,z)) continue;
            // Boulders, and grass or snow that lost the ground below it
            int y=l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)+1,floor=surface(x,z);
            for(;y>=floor;y--) if(boulder(l.getBlockState(p.set(x,y,z)))) set(x,y,z,Blocks.AIR.defaultBlockState());
            floor=surface(x,z);
            heal(x,floor-1,z,skin(x,floor,z));
        }
    }

    /** Small pools of water or lava at the edge are filled in. Rivers and the sea reach beyond the window and stay. */
    private void ponds(ChunkPos chunk) {
        var seen=new BitSet(SIDE*SIDE*(high-low+1));
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++) for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
            if(off(x,z)>Venue.Site.MARGIN+8 && !bare(x,z) || housed(x,z)) continue;
            int top=l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
            for(int y=Math.min(top,high);y>Math.max(low,top-8);y--) {
                var fluid=l.getFluidState(p.set(x,y,z));
                if(fluid.isEmpty() || seen.get(index(x,y,z)) || mine(p)) continue;
                var pool=new ArrayList<BlockPos>(List.of(p.immutable()));
                seen.set(index(x,y,z));
                boolean lava=fluid.is(FluidTags.LAVA),wide=false;
                for(int n=0;n<pool.size();n++) for(var d:Direction.values()) {
                    var q=pool.get(n).relative(d);
                    if(q.getX()<x0 || q.getZ()<z0 || q.getX()>=x0+SIDE || q.getZ()>=z0+SIDE || q.getY()<low || q.getY()>high) { wide=true;continue; }
                    int k=index(q.getX(),q.getY(),q.getZ());
                    if(seen.get(k) || l.getFluidState(q).isEmpty()) continue;
                    seen.set(k);pool.add(q);
                }
                if(!lava && (wide || pool.size()>500)) continue;
                for(var q:pool) {
                    boolean open=!earth(l.getBlockState(q.above()),q.getX(),q.getY()+1,q.getZ()) && l.getFluidState(q.above()).isEmpty();
                    l.setBlock(q,(open?Blocks.GRASS_BLOCK:Blocks.DIRT).defaultBlockState(),Block.UPDATE_CLIENTS);
                    // The rim of a lava pool is bare stone.
                    if(open) for(var d:Direction.Plane.HORIZONTAL) for(int up=0;up<2;up++) {
                        var rim=q.relative(d).above(up);
                        if(l.getBlockState(rim).is(BlockTags.BASE_STONE_OVERWORLD) && l.isEmptyBlock(rim.above())) l.setBlock(rim,Blocks.GRASS_BLOCK.defaultBlockState(),Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    /** Whole trees go where none may stand. A tree outside loses nothing, and leaves without a tree disappear. */
    private void trees(ChunkPos chunk) {
        var tree=new int[SIDE*SIDE*(high-low+1)];
        var gone=new ArrayList<Boolean>(List.of(true));
        var edge=new ArrayDeque<int[]>();
        var around=new BlockPos.MutableBlockPos();
        int least=Math.max(low,ground-16);
        for(int x=x0;x<x0+SIDE;x++) for(int z=z0;z<z0+SIDE;z++) for(int y=Math.min(high,l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z));y>=least;y--) {
            if(tree[index(x,y,z)]!=0 || !wood(l.getBlockState(around.set(x,y,z))) || mine(around)) continue;
            // All logs that touch each other are one trunk. It is rooted where it stands on the land.
            int name=gone.size();
            boolean rooted=false,wrong=false;
            var part=new ArrayList<int[]>(List.of(new int[]{x,y,z}));
            tree[index(x,y,z)]=name;
            for(int n=0;n<part.size();n++) {
                int[] a=part.get(n);
                edge.add(new int[]{a[0],a[1],a[2],0});
                if(earth(l.getBlockState(around.set(a[0],a[1]-1,a[2])),a[0],a[1]-1,a[2])) { rooted=true;wrong|=bare(a[0],a[2]); }
                wrong|=off(a[0],a[2])==0;
                // What lies outside the window is judged by its own chunk.
                if(a[0]==x0 || a[2]==z0 || a[0]==x0+SIDE-1 || a[2]==z0+SIDE-1) rooted=true;
                for(int k=0;k<27;k++) {
                    int bx=a[0]+k%3-1,by=a[1]+k/3%3-1,bz=a[2]+k/9-1;
                    if(bx<x0 || bz<z0 || bx>=x0+SIDE || bz>=z0+SIDE || by<least || by>high || tree[index(bx,by,bz)]!=0 || !wood(l.getBlockState(around.set(bx,by,bz))) || mine(around)) continue;
                    tree[index(bx,by,bz)]=name;
                    part.add(new int[]{bx,by,bz});
                }
            }
            gone.add(wrong || !rooted);
        }
        while(!edge.isEmpty()) {
            int[] a=edge.remove();
            if(a[3]>=7) continue;
            int name=tree[index(a[0],a[1],a[2])];
            for(var d:Direction.values()) {
                int bx=a[0]+d.getStepX(),by=a[1]+d.getStepY(),bz=a[2]+d.getStepZ();
                if(bx<x0 || bz<z0 || bx>=x0+SIDE || bz>=z0+SIDE || by<least || by>high || tree[index(bx,by,bz)]!=0 || !leaf(l.getBlockState(around.set(bx,by,bz)))) continue;
                tree[index(bx,by,bz)]=name;
                edge.add(new int[]{bx,by,bz,a[3]+1});
            }
        }
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++) for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++)
            for(int y=Math.min(high,l.getHeight(Heightmap.Types.WORLD_SURFACE,x,z));y>=least;y--) {
                var s=l.getBlockState(around.set(x,y,z));
                if(!wood(s) && !leaf(s) || mine(around) || !gone.get(tree[index(x,y,z)])) continue;
                l.setBlock(around,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                // Snow that lay on the leaves
                if(l.getBlockState(around.move(Direction.UP)).is(Blocks.SNOW)) l.setBlock(around,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
    }
    private boolean mine(BlockPos at) { return off(at.getX(),at.getZ())==0 && site.plan().blocks.containsKey(at) || housed(at.getX(),at.getZ()); }
    /** Houses and streets of the village next door are none of our business. */
    private final List<net.minecraft.world.level.levelgen.structure.BoundingBox> homes=new ArrayList<>();
    private boolean housed(int x,int z) {
        for(var box:homes) if(x>=box.minX() && x<=box.maxX() && z>=box.minZ() && z<=box.maxZ()) return true;
        return false;
    }
}
