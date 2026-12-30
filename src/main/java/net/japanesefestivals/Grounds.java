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
final class Grounds {
    record Post(String job,Vec3 at,Direction face,BlockPos anchor) {}
    final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();
    final List<Post> people=new ArrayList<>();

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
        Vec3 foot(int x,int y,int z) { return Vec3.atBottomCenterOf(at(x,y,z)); }
    }
    /** Stalls that can turn up. The first five cook. */
    enum Stall {
        SHAVED_ICE("shaved_ice_seller","shaved_ice","blue"), TAKOYAKI("takoyaki_cook","takoyaki","red"), YAKISOBA("yakisoba_cook","yakisoba","yellow"),
        IKAYAKI("squid_griller","ikayaki","blue"), KARAAGE("karaage_cook","karaage","yellow"),
        GOLDFISH("goldfish_keeper","goldfish","red"), SHOOTING("shooting_keeper","shooting","green"), MASKS("shooting_keeper","masks","red");
        final String job,word,cloth;
        Stall(String job,String word,String cloth) { this.job=job;this.word=word;this.cloth=cloth; }
        boolean kitchen() { return ordinal()<5; }
        /** The appliance of Japanese Cuisine that stands on the counter. */
        String cooker() { return switch(this) { case SHAVED_ICE -> "shaved_ice_machine";case IKAYAKI -> "squid_grill";case KARAAGE -> "karaage_fryer";default -> word+"_griddle"; }; }
        int depth() { return this==SHOOTING?4:3; }
    }

    private static BlockState state(String name,Direction facing) {
        var s=Fair.block(name).defaultBlockState();
        return s.hasProperty(FACING)?s.setValue(FACING,facing):s;
    }
    void put(BlockPos p,BlockState s) { blocks.put(p.immutable(),s); }
    private void put(Frame f,int x,int y,int z,String name) { put(f.at(x,y,z),state(name,f.front)); }
    private void put(Frame f,int x,int y,int z,String name,Direction local) { put(f.at(x,y,z),state(name,f.side(local))); }

    /** Striped roof on four posts with the word on the front. Covers x -2..2 and z -1..depth-1. */
    private void tent(Frame f,String cloth,String word,int depth) {
        for(int x=-2;x<=2;x++) for(int z=0;z<depth;z++) {
            boolean post=Math.abs(x)==2 && (z==0 || z==depth-1);
            put(f.at(x,2,z),state(cloth+"_canopy",f.front).setValue(Decor.Canopy.TIER,Math.min(2,depth-1-z)).setValue(Decor.Canopy.POST,post));
            if(post) for(int y=0;y<2;y++) put(f,x,y,z,"stall_post");
        }
        for(int x=-2;x<=2;x++) put(f.at(x,2,-1),state(word+"_noren",f.front).setValue(Decor.Noren.PART,2-x));
        for(int x=-2;x<=2;x+=4) put(f,x,1,-1,x<0?"red_festival_lantern":"white_festival_lantern");
    }

    void stall(Frame f,Stall kind,RandomSource r) {
        tent(f,kind.cloth,kind.word,kind.depth());
        String counter=kind.ordinal()%2==0?"red_stall_counter":"blue_stall_counter";
        switch(kind) {
            case GOLDFISH -> {
                for(int x=-1;x<=1;x++) for(int z=0;z<2;z++) put(f.at(x,0,z),Fair.block("goldfish_tank").defaultBlockState());
                people.add(new Post(kind.job,f.foot(0,0,2),f.front,f.at(0,0,0)));
                put(f,2,0,1,"cooler_box",Direction.EAST);
            }
            case SHOOTING -> {
                for(int x=-1;x<=1;x++) { put(f,x,0,0,counter);put(f,x,0,3,"prize_shelf");put(f,x,0,4,"red_white_curtain");put(f,x,1,4,"red_white_curtain"); }
                people.add(new Post(kind.job,f.foot(-2,0,1),f.side(Direction.EAST),f.at(-1,0,3)));
            }
            case MASKS -> {
                for(int x=-1;x<=1;x++) put(f,x,0,0,counter);
                put(f,-1,0,2,"mask_rack");put(f,-1,1,2,"mask_rack");put(f,1,0,2,"mask_rack");put(f,1,1,2,"mask_rack");
                put(f,-1,1,0,"pinwheel_rack");
                people.add(new Post(kind.job,f.foot(0,0,1),f.front,f.at(-1,0,2)));
            }
            default -> {
                put(f,1,0,0,counter);put(f,-1,0,0,counter);
                put(f.at(0,0,0),Cuisine.busy(kind.cooker()).setValue(FACING,f.front));
                String extra=switch(kind) { case SHAVED_ICE -> "cotton_candy_rack";case TAKOYAKI -> "candy_apple_stand";default -> null; };
                if(extra!=null) put(f,1,1,0,extra);
                else put(f,1,1,0,"ramune");
                // A sample of what the stall cooks.
                put(f,-1,1,0,kind==Stall.SHAVED_ICE?List.of("shaved_ice_strawberry","shaved_ice_melon","shaved_ice_lemon","shaved_ice_blue").get(r.nextInt(4)):kind.word);
                if(kind!=Stall.SHAVED_ICE) put(f,2,0,1,"gas_cylinder",Direction.EAST);
                else put(f,-3,1,0,"ice_flag",Direction.NORTH);
                put(f,-2,0,1,r.nextBoolean()?"cooler_box":"ramune_tub",Direction.WEST);
                people.add(new Post(kind.job,f.foot(0,0,1),f.front,f.at(0,0,0)));
            }
        }
        put(f,-1,0,kind.depth(),"red_white_curtain");put(f,0,0,kind.depth(),"red_white_curtain");put(f,1,0,kind.depth(),"red_white_curtain");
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

    // ---- launch ground ----

    static final int LEFT=-35,RIGHT=35,FRONT=-31,BACK=19;
    static final int STALLS=14;
    /** The launch site lies this far behind the middle of the visitors' ground. Whatever is between them stays as it is. */
    static final int AWAY=100;
    /** Half the size of the launch site. */
    static final int WIDE=25,DEEP=8;
    /** Half the width of the row of mortars. */
    static final int ROW=16;

    /** What the ground is made of. */
    static BlockState floor(int x,int z,RandomSource r) {
        boolean path=z>=-24 && z<=-14 || Math.abs(x)<=2 && z<-1 || z>=-2 && z<=-1 && Math.abs(x)<34;
        if(path) return (r.nextInt(6)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState();
        return Blocks.GRASS_BLOCK.defaultBlockState();
    }
    static BlockState bare(RandomSource r) { return (r.nextInt(3)==0?Blocks.COARSE_DIRT:r.nextInt(3)==0?Blocks.PACKED_MUD:Blocks.GRAVEL).defaultBlockState(); }
    void venue(Frame f,RandomSource r) {
        // Two rows of stalls along a street, open in the middle.
        var lots=new ArrayList<int[]>();
        for(int row=0;row<2;row++) for(int i=0;i<10;i++) lots.add(new int[]{(i<5?-30+6*i:6+6*(i-5)),row});
        Collections.shuffle(lots,new Random(r.nextLong()));
        var kinds=new ArrayList<>(List.of(Stall.values()));
        for(int i=0;i<lots.size();i++) {
            int x=lots.get(i)[0];
            boolean near=lots.get(i)[1]==0;
            if(i%8==0) Collections.shuffle(kinds,new Random(r.nextLong()));
            if(i<STALLS) stall(near?f.turned(x,0,-13,Direction.NORTH):f.turned(x,0,-25,Direction.SOUTH),kinds.get(i%8),r);
            else {
                int z=near?-13:-25;
                var face=near?Direction.NORTH:Direction.SOUTH;
                put(f,x-1,0,z,"festival_bench",face);put(f,x,0,z,"festival_bench",face);put(f,x+2,0,z,"trash_bins",face);
                nobori(f,x-2,z,"festival");
            }
        }
        // Lanterns over the street.
        for(int x:new int[]{-33,-21,-9,-3,3,9,21,33}) for(int z=-24;z<=-14;z++) {
            if(z==-24 || z==-14) { for(int y=0;y<4;y++) put(f,x,y,z,"yagura_post");put(f,x,4,z,"lantern_pole"); }
            else put(f,x,4,z,"lantern_string",Direction.EAST);
        }
        // Entrance
        for(int x=-3;x<=3;x++) {
            if(Math.abs(x)==3) { for(int y=0;y<4;y++) put(f,x,y,-30,"yagura_post");put(f,x,4,-30,"lantern_pole"); }
            else { put(f,x,4,-30,"lantern_string");put(f,x,3,-30,"red_white_curtain"); }
        }
        for(int x:new int[]{-9,-7,-5,5,7,9}) nobori(f,x,-30,Math.abs(x)==7?"festival":"fireworks");
        put(f,4,0,-29,"festival_board");
        // Dance ground
        yagura(f.turned(-25,0,5,Direction.NORTH),6);
        for(int x=-31;x<=-19;x+=6) put(f,x,0,-4,"festival_bench");
        // Seats look towards the launch line. Mats in front, benches behind them, so that nobody blocks the view.
        for(int x=-11;x<=33;x++) for(int z=6;z<=13;z++) {
            int block=Math.floorDiv(x+11,5),row=(z-6)/4;
            if(Math.floorMod(x+11,5)==4 || (z-6)%4==3) continue;
            put(f,x,0,z,(block+row)%3==0?"straw_mat":"blue_sheet");
        }
        for(int z=1;z<=4;z+=2) for(int x=-11;x<=33;x++) if(Math.floorMod(x+11,9)<7) put(f,x,0,z,"spectator_bench",Direction.SOUTH);
        // Barrier in front of the launch area
        for(int x=LEFT+1;x<RIGHT;x++) if(Math.floorMod(x,3)!=2) put(f,x,0,17,"barricade",Direction.NORTH);
            else put(f,x,0,17,"traffic_cone");
        // Headquarters
        tent(f.turned(28,0,-7,Direction.NORTH),"white","headquarters",3);
        for(int x=27;x<=29;x++) put(f,x,0,-7,"wooden_stall_counter");
        put(f,31,0,-6,"generator",Direction.EAST);put(f,24,0,-7,"fire_buckets");put(f,25,0,-9,"trash_bins");
        for(int[] p:new int[][]{{-34,-9},{34,-9},{-13,15},{14,15},{34,15}}) {
            for(int y=0;y<4;y++) put(f,p[0],y,p[1],"stall_post");
            put(f,p[0],4,p[1],p[0]==14 || p[0]==-13?"loudspeaker":"floodlight",Direction.NORTH);
        }
        // A pyrotechnician at the headquarters sells to the visitors.
        people.add(new Post("pyrotechnician",f.foot(28,0,-6),f.front,f.at(28,0,-7)));
    }
    /** Mortars and batteries, with the crew and their stores at the side. The front looks towards the visitors. */
    void launchSite(Frame f) {
        for(int x=-ROW;x<=ROW;x+=4) put(f.at(x,0,0),Festivals.MORTAR.get().defaultBlockState());
        for(int x=-ROW+2;x<=ROW;x+=4) put(f,x,0,3,"tube_rack");
        for(int x=-10;x<=10;x+=20) put(f.at(x,0,-3),Festivals.SALVO.get().defaultBlockState());
        for(int x=-3;x<=3;x++) put(f.at(x,0,-4),Festivals.GROUND.get().defaultBlockState().setValue(GroundRack.FACING,f.front));
        for(int x=-14;x<=14;x+=28) put(f.at(x,0,-3),Festivals.STAND.get().defaultBlockState());
        tent(f.turned(-21,0,0,Direction.EAST),"white","plain",3);
        put(f.at(-22,0,-1),Festivals.BENCH.get().defaultBlockState());
        put(f.at(-22,0,1),Festivals.RACK.get().defaultBlockState());
        put(f.at(-22,0,0),Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.UP));
        put(f,-17,0,5,"fire_buckets");put(f,-17,0,-5,"fire_buckets");put(f,20,0,2,"fire_buckets",Direction.WEST);put(f,20,0,4,"generator",Direction.WEST);
        put(f,-19,0,-6,"floodlight",Direction.SOUTH);put(f,19,0,-6,"floodlight",Direction.SOUTH);
        for(int x=-WIDE+1;x<WIDE;x++) for(int z=-DEEP;z<=DEEP;z+=2*DEEP) put(f,x,0,z,Math.floorMod(x,4)==2?"traffic_cone":"barricade",z<0?Direction.NORTH:Direction.SOUTH);
        for(int z=-DEEP+1;z<DEEP;z++) for(int x=-WIDE;x<=WIDE;x+=2*WIDE) {
            // Way in for the crew
            if(x<0 && Math.abs(z)<2) continue;
            put(f,x,0,z,Math.floorMod(z,4)==2?"traffic_cone":"barricade",x<0?Direction.WEST:Direction.EAST);
        }
        people.add(new Post("pyrotechnician",f.foot(-18,0,-1),f.side(Direction.EAST),f.at(-22,0,-1)));
        people.add(new Post("pyrotechnician",f.foot(-17,0,1),f.side(Direction.EAST),f.at(-22,0,-1)));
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
            if(l.getBlockEntity(p) instanceof Gallery.Prizes prizes) { prizes.stock=true;prizes.setChanged();l.scheduleTick(p,s.getBlock(),1); }
            if(s.is(Blocks.BARREL) && l.getBlockEntity(p) instanceof RandomizableContainerBlockEntity barrel) barrel.setLootTable(Venue.STORES,r.nextLong());
        });
        for(var who:people) if(box==null || box.isInside(BlockPos.containing(who.at))) Keepers.hire(l,who.job,who.at,who.face,who.anchor);
    }
}
