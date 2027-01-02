package net.japanesefestivals;

import java.util.*;
import net.japanesecuisine.Cuisine;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;

/** Plans of stalls, the drum tower and the launch ground. A plan knows nothing of the world, so villages and world generation share it. */
class Grounds {
    record Post(String job,Vec3 at,Direction face,BlockPos anchor) {}
    final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();
    final List<Post> people=new ArrayList<>();
    final List<Guest.Visit> guests=new ArrayList<>();
    /** Goldfish in the water of the grounds. */
    final List<BlockPos> fish=new ArrayList<>();
    /** What the level ground is covered with, if the plan says anything about it. */
    BlockState floor(int x,int z,RandomSource r) { return Blocks.GRASS_BLOCK.defaultBlockState(); }

    /**
     * Coordinates of something with a front: z runs from the front to the back and x to the left of someone who looks at it.
     * Blocks in a frame face its front unless they are turned.
     */
    record Frame(BlockPos origin,Direction front) {
        BlockPos at(int x,int y,int z) { return origin.relative(front.getClockWise(),x).relative(front.getOpposite(),z).above(y); }
        Direction side(Direction local) {
            return switch(local) { case SOUTH -> front.getOpposite();case EAST -> front.getClockWise();case WEST -> front.getCounterClockWise();default -> front; };
        }
        Frame turned(int x,int y,int z,Direction local) { return new Frame(at(x,y,z),side(local)); }
        /** Anywhere between the cells, counted from the middle of the floor of the first one. */
        Vec3 spot(double x,double y,double z) {
            var left=front.getClockWise();
            return Vec3.atBottomCenterOf(origin).add(x*left.getStepX()-z*front.getStepX(),y,x*left.getStepZ()-z*front.getStepZ());
        }
        Vec3 foot(int x,int y,int z) { return Vec3.atBottomCenterOf(at(x,y,z)); }
    }
    /** Stalls that can turn up. The first five cook. What follows a colon in the trade is all that they sell. */
    enum Stall {
        SHAVED_ICE("shaved_ice_seller","shaved_ice","blue"), TAKOYAKI("takoyaki_cook","takoyaki","red"), YAKISOBA("yakisoba_cook","yakisoba","yellow"),
        IKAYAKI("squid_griller","ikayaki","blue"), KARAAGE("karaage_cook","karaage","yellow"),
        GOLDFISH("goldfish_keeper","goldfish","red"), SHOOTING("shooting_keeper","shooting","green"), MASKS("shooting_keeper","masks","red"),
        CANDY_APPLE("shaved_ice_seller:candy_apple","candy_apple","red"), COTTON_CANDY("shaved_ice_seller:cotton_candy","cotton_candy","white"),
        FRANKFURTER("squid_griller:frankfurter","frankfurter","yellow"), DANGO("takoyaki_cook:dango","dango","green"), RAMUNE("shaved_ice_seller:ramune","ramune","blue");
        final String job,word,cloth;
        Stall(String job,String word,String cloth) { this.job=job;this.word=word;this.cloth=cloth; }
        boolean kitchen() { return ordinal()<5; }
        /** The appliance of Japanese Cuisine that stands on the counter. */
        String cooker() { return switch(this) { case SHAVED_ICE -> "shaved_ice_machine";case IKAYAKI -> "squid_grill";case KARAAGE -> "karaage_fryer";default -> word+"_griddle"; }; }
        int depth() { return this==SHOOTING?4:3; }
    }

    static BlockState state(String name,Direction facing) {
        var s=Fair.block(name).defaultBlockState();
        return s.hasProperty(FACING)?s.setValue(FACING,facing):s;
    }
    void put(BlockPos p,BlockState s) { blocks.put(p.immutable(),s); }
    void put(Frame f,int x,int y,int z,String name) { put(f.at(x,y,z),state(name,f.front)); }
    void put(Frame f,int x,int y,int z,String name,Direction local) { put(f.at(x,y,z),state(name,f.side(local))); }

    /** Striped roof on four posts with the word on the front. Covers x -2..2 and z -1..depth-1. Bulbs light the counter below its edge. */
    void tent(Frame f,String cloth,String word,int depth) {
        for(int x=-2;x<=2;x++) for(int z=0;z<depth;z++) {
            boolean post=Math.abs(x)==2 && (z==0 || z==depth-1);
            put(f.at(x,2,z),state(cloth+"_canopy",f.front).setValue(Decor.Canopy.TIER,Math.min(2,depth-1-z)).setValue(Decor.Canopy.POST,post)
                .setValue(Decor.Canopy.LEFT,x==2).setValue(Decor.Canopy.RIGHT,x==-2).setValue(Decor.Canopy.BULB,z==0));
            if(post) for(int y=0;y<2;y++) put(f,x,y,z,"stall_post");
        }
        for(int x=-2;x<=2;x++) put(f.at(x,2,-1),state(word+"_noren",f.front).setValue(Decor.Noren.PART,2-x));
    }

    private static final String[] DYES={"red","blue","yellow","green","wooden"};
    void stall(Frame f,Stall kind,RandomSource r) {
        int depth=kind.depth();
        tent(f,r.nextInt(4)==0?Fair.STRIPES.get(r.nextInt(Fair.STRIPES.size())):kind.cloth,kind.word,depth);
        if(r.nextInt(3)>0) for(int x=-2;x<=2;x+=4) put(f,x,1,-1,(x<0?"red":r.nextBoolean()?"white":"yellow")+"_festival_lantern");
        String counter=DYES[r.nextInt(DYES.length)]+"_stall_counter";
        switch(kind) {
            case GOLDFISH -> {
                for(int x=-1;x<=1;x++) for(int z=0;z<2;z++) put(f.at(x,0,z),Fair.block("goldfish_tank").defaultBlockState());
                put(f,2,0,1,"folding_table",Direction.EAST);
                put(f.at(2,1,1),Fair.block("goldfish_bowl").defaultBlockState());
                people.add(new Post(kind.job,f.foot(0,0,2),f.front,f.at(0,0,0)));
                guests(f,-1.6,.55f,0,r);
                return;
            }
            case SHOOTING -> {
                for(int x=-1;x<=1;x++) { put(f,x,0,0,counter);put(f,x,0,3,"prize_shelf");for(int y=0;y<2;y++) put(f,x,y,4,"red_white_curtain"); }
                people.add(new Post(kind.job,f.foot(-2,0,1),f.side(Direction.EAST),f.at(-1,0,3)));
                guests(f,-1.4,.5f,.1f,r);
                return;
            }
            case MASKS -> {
                for(int x=-1;x<=1;x++) put(f,x,0,0,counter);
                for(int x=-1;x<=1;x+=2) for(int y=0;y<2;y++) put(f,x,y,2,"mask_rack");
                put(f,-1,1,0,"pinwheel_rack");
            }
            case CANDY_APPLE -> { for(int x=-1;x<=1;x++) { put(f,x,0,0,counter);put(f,x,1,0,x==0?"candy_apple":"candy_apple_stand"); } }
            case COTTON_CANDY -> { for(int x=-1;x<=1;x++) put(f,x,0,0,counter);put(f,-1,1,0,"cotton_candy_rack");put(f,1,1,0,r.nextBoolean()?"cotton_candy":"cotton_candy_rack"); }
            case RAMUNE -> { for(int x=-1;x<=1;x+=2) put(f,x,0,0,"ramune_tub");put(f,0,0,0,counter);put(f,0,1,0,"ramune");put(f,1,0,2,"drink_crates"); }
            case FRANKFURTER,DANGO -> {
                for(int x=-1;x<=1;x++) put(f,x,0,0,counter);
                for(int x=-1;x<=1;x+=2) put(f,x,1,0,kind==Stall.DANGO?"mitarashi_dango":"frankfurter");
            }
            default -> {
                put(f,1,0,0,counter);put(f,-1,0,0,counter);
                boolean wide=appliance(f,kind);
                // A sample of what the stall cooks. Beside a wide griddle one counter is left for it, and the rest goes on a table at the side.
                put(f,wide?1:-1,1,0,kind==Stall.SHAVED_ICE?List.of("shaved_ice_strawberry","shaved_ice_melon","shaved_ice_lemon","shaved_ice_blue").get(r.nextInt(4)):kind.word);
                if(wide) put(f,1,0,1,counter);
                put(f,1,1,wide?1:0,r.nextBoolean()?"ramune":kind==Stall.SHAVED_ICE?"cotton_candy":"frankfurter");
                if(kind==Stall.SHAVED_ICE) put(f,-3,1,0,"ice_flag",Direction.NORTH);
            }
        }
        people.add(new Post(kind.job,f.foot(0,0,1),f.front,f.at(kind==Stall.RAMUNE?1:-1,0,kind==Stall.MASKS?2:0)));
        // Every keeper has other things standing about.
        boolean fire=kind==Stall.FRANKFURTER || kind==Stall.DANGO || kind.kitchen() && kind!=Stall.SHAVED_ICE;
        put(f,2,0,1,fire?"gas_cylinder":r.nextBoolean()?"drink_crates":"cooler_box",Direction.EAST);
        put(f,-2,0,1,r.nextInt(3)==0?"drink_crates":r.nextBoolean()?"cooler_box":"ramune_tub",Direction.WEST);
        if(r.nextInt(5)<2) put(f,3,0,0,"menu_board");
        if(r.nextInt(5)==0) put(f,-3,0,1,"trash_bins");
        boolean low=r.nextInt(3)>0;
        for(int x=-1;x<=1;x++) for(int y=0;y<(low?1:2);y++) put(f,x,y,depth,r.nextInt(8)==0 && low?"bamboo_lattice":"red_white_curtain");
        guests(f,-1.35,.4f,.13f,r);
    }
    /** Customers at the counter, and some who wait behind them. */
    private void guests(Frame f,double z,float share,float queue,RandomSource r) {
        float looks=f.front.getOpposite().toYRot();
        for(int x=-1;x<=1;x++) for(int row=0;row<2;row++) if(r.nextFloat()<(row==0?share:queue))
            guests.add(Guest.Visit.stand(f.spot(x+.3*(r.nextFloat()-.5),0,z-row*.95-.15*r.nextFloat()),looks+30*(r.nextFloat()-.5f),f.at(0,0,0)));
    }
    /** Sets the appliance of the stall behind the counter with all its blocks. True if it is two blocks wide. */
    boolean appliance(Frame f,Stall kind) {
        var s=Cuisine.busy(kind.cooker()).setValue(FACING,f.front);
        put(f.at(0,0,0),s);
        if(!(s.getBlock().getStateDefinition().getProperty("part") instanceof IntegerProperty part)) return false;
        // The first block is at the lower left as seen from the front. The ice machine goes on upwards, the griddles to the right.
        boolean high=kind==Stall.SHAVED_ICE;
        put(high?f.at(0,1,0):f.at(-1,0,0),s.setValue(part,1));
        return !high;
    }
    void nobori(Frame f,int x,int z,String name) {
        for(var half:DoubleBlockHalf.values()) put(f.at(x,half==DoubleBlockHalf.UPPER?1:0,z),state(name+"_nobori",f.front).setValue(Decor.Nobori.HALF,half));
    }

    /** The tower in the middle of a dance: a drum on a stage with red and white cloth, five blocks square. */
    void yagura(Frame f,int strings) {
        for(int x=-2;x<=2;x+=4) for(int z=-2;z<=2;z+=4) for(int y=0;y<6;y++) put(f,x,y,z,"yagura_post");
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            boolean corner=Math.abs(x)==2 && Math.abs(z)==2;
            if(!corner) put(f.at(x,2,z),Blocks.SPRUCE_PLANKS.defaultBlockState());
            var out=z==-2?Direction.NORTH:z==2?Direction.SOUTH:x==2?Direction.EAST:x==-2?Direction.WEST:null;
            if(out==null || corner) continue;
            put(f,x,1,z,"red_white_curtain",out);
            if(!(x==-1 && z==2)) put(f,x,3,z,"yagura_railing",out);
        }
        for(int y=0;y<3;y++) {
            put(f.at(-1,y,2),Blocks.SPRUCE_LOG.defaultBlockState());
            put(f.at(-1,y,3),Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,f.side(Direction.SOUTH)));
        }
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) {
            int ring=Math.max(Math.abs(x),Math.abs(z));
            put(f.at(x,6,z),(ring==3?Blocks.DARK_OAK_SLAB:Blocks.DARK_OAK_PLANKS).defaultBlockState());
            if(ring<2) put(f.at(x,7,z),Blocks.DARK_OAK_SLAB.defaultBlockState());
        }
        for(var side:List.of(Direction.NORTH,Direction.SOUTH)) for(int x=-1;x<=1;x+=2) put(f,x,5,side==Direction.NORTH?-2:2,"red_festival_lantern",side);
        for(int z=-1;z<=1;z+=2) { put(f,-2,5,z,"white_festival_lantern",Direction.WEST);put(f,2,5,z,"white_festival_lantern",Direction.EAST); }
        put(f,0,3,0,"taiko");
        people.add(new Post("drummer",f.foot(0,3,1),f.front,f.at(0,3,0)));
        for(int side=-1;side<=1;side+=2) for(int i=1;i<=strings;i++) {
            if(i<strings) { put(f,side*(2+i),4,0,"lantern_string");continue; }
            for(int y=0;y<4;y++) put(f,side*(2+i),y,0,"yagura_post");
            put(f,side*(2+i),4,0,"lantern_pole");
        }
    }

    // ---- a large festival ----

    /** The visitors' ground, seen from its entrance at the front. */
    static final int LEFT=-80,RIGHT=80,FRONT=-70,BACK=60;
    /** The launch site lies this far behind the middle of the visitors' ground. Whatever is between them stays as it is. */
    static final int AWAY=300;
    /** Half the size of the launch site. It is wider than the visitors' ground. Those of version 0.8.1 were half as wide. */
    static final int WIDE=88,NARROW=44,DEEP=16;
    /** Half the width of the row of mortars. */
    static int row(int wide) { return wide-12; }
    /** Distance of the batteries from the middle. */
    static int[] sides(int wide) { return wide==NARROW?new int[]{10,26}:new int[]{12,36,60}; }
    /** Places of the fan stands, from left to right. */
    static int[] fans(int wide) { return java.util.stream.IntStream.rangeClosed(-6,6).filter(i->wide!=NARROW || i!=0 && Math.abs(i)<4).map(i->i*(wide==NARROW?8:12)).toArray(); }
    static final int FAN_Z=-10;
    static BlockState bare(RandomSource r) { return (r.nextInt(3)==0?Blocks.COARSE_DIRT:r.nextInt(3)==0?Blocks.PACKED_MUD:Blocks.GRAVEL).defaultBlockState(); }

    void pole(Frame f,int x,int z,int high,String post,String top) {
        for(int y=0;y<high;y++) put(f,x,y,z,post);
        put(f,x,high,z,top,Direction.NORTH);
    }
    /** Lanterns on a wire between two poles, along x. */
    void wire(Frame f,int from,int to,int z) {
        for(int x=from+1;x<to;x++) put(f,x,4,z,"lantern_string");
        for(int x=from;x<=to;x+=to-from) pole(f,x,z,4,"yagura_post","lantern_pole");
    }
    void cross(Frame f,int x,int from,int to) {
        for(int z=from+1;z<to;z++) put(f,x,4,z,"lantern_string",Direction.EAST);
        for(int z=from;z<=to;z+=to-from) pole(f,x,z,4,"yagura_post","lantern_pole");
    }

    /** Mortars and batteries, with the crew and their stores at the side. The front looks towards the visitors. */
    void launchSite(Frame f,int wide) {
        int row=row(wide),side=wide-5;
        for(int x=-row;x<=row;x+=4) {
            put(f.at(x,0,0),Festivals.MORTAR.get().defaultBlockState());
            if(x<row) { put(f,x+2,0,4,"tube_rack");put(f,x+2,0,7,"tube_rack"); }
        }
        for(int away:sides(wide)) for(int x=-away;x<=away;x+=2*away) put(f.at(x,0,-4),Festivals.SALVO.get().defaultBlockState());
        for(int middle:wide==NARROW?new int[]{0}:new int[]{-48,0,48}) for(int x=middle-4;x<=middle+4;x++) put(f.at(x,0,-8),Festivals.GROUND.get().defaultBlockState().setValue(GroundRack.FACING,f.front));
        for(int x:fans(wide)) put(f.at(x,0,FAN_Z),Festivals.STAND.get().defaultBlockState());
        // Two tents of stores, with a bench for the last touches between them
        for(int z=-5;z<=5;z+=10) {
            tent(f.turned(1-side,0,z,Direction.EAST),"white","plain",3);
            put(f.at(-side,0,z-1),Festivals.RACK.get().defaultBlockState());
            put(f.at(-side,0,z+1),Festivals.RACK.get().defaultBlockState());
            put(f.at(-side,0,z),Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.UP));
        }
        put(f.at(-side,0,0),Festivals.BENCH.get().defaultBlockState());
        for(int x=wide==NARROW?-16:-64;x<=(wide==NARROW?16:64);x+=16) put(f,x,0,11,"fire_buckets");
        put(f,4-side,0,10,"fire_buckets");put(f,4-side,0,-10,"fire_buckets");
        // The control desk stands well to the side.
        tent(f.turned(side,0,0,Direction.WEST),"white","headquarters",3);
        for(int z=-1;z<=1;z++) put(f,side,0,z,"wooden_stall_counter",Direction.WEST);
        put(f,side+1,0,5,"generator",Direction.WEST);put(f,side+1,0,-5,"fire_buckets",Direction.WEST);
        for(int x=2-wide;x<=wide-2;x+=wide==NARROW?2*wide-4:wide-2) for(int z=-14;z<=14;z+=28) pole(f,x,z,5,"stall_post","floodlight");
        for(int x=-wide+1;x<wide;x++) for(int z=-DEEP;z<=DEEP;z+=2*DEEP) put(f,x,0,z,Math.floorMod(x,4)==2?"traffic_cone":"barricade",z<0?Direction.NORTH:Direction.SOUTH);
        for(int z=-DEEP+1;z<DEEP;z++) for(int x=-wide;x<=wide;x+=2*wide) {
            // Way in for the crew
            if(x<0 && Math.abs(z)<3) continue;
            put(f,x,0,z,Math.floorMod(z,4)==2?"traffic_cone":"barricade",x<0?Direction.WEST:Direction.EAST);
        }
        // They walk between all of this. See Keepers.
        int[][] places=wide==NARROW?new int[][]{{-36,0},{-34,3},{-18,2},{2,-2},{20,2},{36,-3}}:new int[][]{{-80,0},{-78,3},{-62,2},{-42,-2},{-22,2},{-2,-2},{18,2},{38,-2},{58,2},{80,-3}};
        for(int[] at:places) people.add(new Post("pyrotechnician",f.foot(at[0],0,at[1]),f.side(Direction.EAST),f.at(-side,0,0)));
    }

    // ---- into the world ----

    /** With a box, only the part inside it. */
    void build(WorldGenLevel l,BoundingBox box,RandomSource r) {
        blocks.forEach((p,plain)->{
            if(box!=null && !box.isInside(p)) return;
            var s=plain;
            if(s.getBlock() instanceof Goldfish.Tank) for(var side:Direction.Plane.HORIZONTAL)
                s=s.setValue(Goldfish.Tank.OPEN.get(side),blocks.getOrDefault(p.relative(side),Blocks.AIR.defaultBlockState()).is(s.getBlock()));
            l.setBlock(p,s,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            // The second half of a wide appliance has nothing to remember. A chunk in the making expects it of every block of its kind.
            if(s.getBlock() instanceof EntityBlock kind && kind.newBlockEntity(p,s)==null) l.getChunk(p).removeBlockEntity(p);
            if(s.getBlock() instanceof Gallery.Shelf && l.getBlockEntity(p) instanceof Gallery.Prizes prizes) { prizes.stock=true;prizes.setChanged();l.scheduleTick(p,s.getBlock(),1); }
            if(s.is(Blocks.BARREL) && l.getBlockEntity(p) instanceof RandomizableContainerBlockEntity barrel) barrel.setLootTable(Venue.STORES,r.nextLong());
        });
        for(var who:people) if(box==null || box.isInside(BlockPos.containing(who.at))) Keepers.hire(l,who.job,who.at,who.face,who.anchor);
        for(var visit:guests) if(box==null || box.isInside(BlockPos.containing(visit.at()))) Guest.arrive(l,visit,r.nextInt());
        for(var p:fish) if(box==null || box.isInside(p)) Goldfish.Fish.release(l,Goldfish.Breed.values()[r.nextInt(3)],Vec3.atCenterOf(p));
    }
}
