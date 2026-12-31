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
                boolean wide=appliance(f,kind);
                String extra=switch(kind) { case SHAVED_ICE -> "cotton_candy_rack";case TAKOYAKI -> "candy_apple_stand";default -> "ramune"; };
                // A sample of what the stall cooks. Beside a wide griddle one counter is left for it, and the rest goes on a table at the side.
                put(f,wide?1:-1,1,0,kind==Stall.SHAVED_ICE?List.of("shaved_ice_strawberry","shaved_ice_melon","shaved_ice_lemon","shaved_ice_blue").get(r.nextInt(4)):kind.word);
                if(wide) put(f,1,0,1,counter);
                put(f,1,1,wide?1:0,extra);
                if(kind!=Stall.SHAVED_ICE) put(f,2,0,1,"gas_cylinder",Direction.EAST);
                else put(f,-3,1,0,"ice_flag",Direction.NORTH);
                put(f,-2,0,1,r.nextBoolean()?"cooler_box":"ramune_tub",Direction.WEST);
                people.add(new Post(kind.job,f.foot(0,0,1),f.front,f.at(0,0,0)));
            }
        }
        put(f,-1,0,kind.depth(),"red_white_curtain");put(f,0,0,kind.depth(),"red_white_curtain");put(f,1,0,kind.depth(),"red_white_curtain");
    }
    /** Sets the appliance of the stall behind the counter with all its blocks. True if it is two blocks wide. */
    private boolean appliance(Frame f,Stall kind) {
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
    static final int STALLS=48;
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
    /** Middle of the dance ground. */
    private static final int DANCE_X=-56,DANCE_Z=22;
    /** Streets of stalls, from one side to the other. */
    private static final int[] STREETS={-58,-35};

    /** What the ground is made of. */
    static BlockState floor(int x,int z,RandomSource r) {
        boolean path=Math.abs(x)<=4 && z<-4 || z>=-9 && z<=-3 && Math.abs(x)<=78 || Math.abs(x)<=1 && z>=-3 && z<=57;
        for(int street:STREETS) path|=z>=street && z<=street+10 && Math.abs(x)<=74;
        double ring=Math.hypot(x-DANCE_X,z-DANCE_Z);
        path|=ring>=8.5 && ring<13.5;
        if(path) return (r.nextInt(6)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState();
        return (ring<8.5 && r.nextInt(3)==0?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState();
    }
    static BlockState bare(RandomSource r) { return (r.nextInt(3)==0?Blocks.COARSE_DIRT:r.nextInt(3)==0?Blocks.PACKED_MUD:Blocks.GRAVEL).defaultBlockState(); }

    private void pole(Frame f,int x,int z,int high,String post,String top) {
        for(int y=0;y<high;y++) put(f,x,y,z,post);
        put(f,x,high,z,top,Direction.NORTH);
    }
    /** Lanterns on a wire between two poles, along x. */
    private void wire(Frame f,int from,int to,int z) {
        for(int x=from+1;x<to;x++) put(f,x,4,z,"lantern_string");
        for(int x=from;x<=to;x+=to-from) pole(f,x,z,4,"yagura_post","lantern_pole");
    }
    private void cross(Frame f,int x,int from,int to) {
        for(int z=from+1;z<to;z++) put(f,x,4,z,"lantern_string",Direction.EAST);
        for(int z=from;z<=to;z+=to-from) pole(f,x,z,4,"yagura_post","lantern_pole");
    }

    void venue(Frame f,RandomSource r) {
        // Two streets with stalls on both sides. The lots without a stall are places to rest.
        var lots=new ArrayList<int[]>();
        for(int street:STREETS) for(int side=0;side<2;side++) for(int i=0;i<9;i++) for(int half=-1;half<=1;half+=2) lots.add(new int[]{half*(9+7*i),side==0?street+11:street-1,side});
        Collections.shuffle(lots,new Random(r.nextLong()));
        var kinds=new ArrayList<>(List.of(Stall.values()));
        for(int i=0;i<lots.size();i++) {
            int x=lots.get(i)[0],z=lots.get(i)[1];
            var face=lots.get(i)[2]==0?Direction.NORTH:Direction.SOUTH;
            if(i%8==0) Collections.shuffle(kinds,new Random(r.nextLong()));
            if(i<STALLS) stall(f.turned(x,0,z,face),kinds.get(i%8),r);
            else if(i%3!=0) {
                put(f,x-1,0,z,"festival_bench",face);put(f,x,0,z,"festival_bench",face);put(f,x+2,0,z,"trash_bins",face);
                nobori(f,x-2,z,"festival");
            } else {
                tent(f.turned(x,0,z,face),"white","plain",3);
                int back=face==Direction.NORTH?1:-1;
                for(int k=-1;k<=1;k++) put(f,x+k,0,z+back,"festival_bench",face);
            }
        }
        for(int street:STREETS) for(int x=-72;x<=72;x+=12) if(x!=0) cross(f,x,street,street+10);

        // Entrance: a gate over the way in, with flags on both sides of it
        for(int side=-1;side<=1;side+=2) {
            for(int x=6;x<=7;x++) for(int y=0;y<7;y++) put(f,side*x,y,-68,"yagura_post");
            for(int y=0;y<5;y++) put(f,side*7,y,-67,"red_white_curtain");
            put(f,side*5,5,-68,"red_festival_lantern");put(f,side*3,5,-68,"white_festival_lantern");put(f,side,5,-68,"red_festival_lantern");
            for(int x=11;x<=35;x+=3) nobori(f,side*x,-69,x%2==0?"festival":"fireworks");
            for(int z=-66;z<=-60;z+=3) nobori(f,side*6,z,"fireworks");
        }
        for(int x=-7;x<=7;x++) { put(f.at(x,6,-68),Blocks.DARK_OAK_PLANKS.defaultBlockState());put(f.at(x,7,-68),Blocks.DARK_OAK_SLAB.defaultBlockState()); }
        put(f,9,0,-67,"festival_board");put(f,10,0,-67,"festival_board");
        // The way to the seats, under lanterns
        for(int z:new int[]{-45,-41,-22,-16,-11}) wire(f,-6,6,z);
        // Promenade in front of the seats
        for(int x=-72;x<72;x+=12) if(x<-12 || x>=12) wire(f,x,x+12,-10);

        dance(f);
        seats(f);

        // Headquarters, first aid and tents to rest in, along the promenade
        for(int x:new int[]{-68,-56,-44,-32,20,32,44}) {
            tent(f.turned(x,0,-13,Direction.SOUTH),"white","plain",3);
            for(int k=-1;k<=1;k++) put(f,x+k,0,-15,"festival_bench",Direction.SOUTH);
            put(f,x+3,0,-14,x%8==0?"cooler_box":"trash_bins",Direction.SOUTH);
        }
        for(int x=58;x<=70;x+=6) tent(f.turned(x,0,-13,Direction.SOUTH),"white","headquarters",3);
        for(int x=57;x<=71;x++) if((x-57)%6<3) put(f,x,0,-13,"wooden_stall_counter",Direction.SOUTH);
        put(f,74,0,-15,"generator",Direction.EAST);put(f,74,0,-13,"fire_buckets");put(f,54,0,-14,"cooler_box",Direction.SOUTH);
        // A pyrotechnician at the headquarters sells to the visitors.
        people.add(new Post("pyrotechnician",f.foot(64,0,-14),f.side(Direction.SOUTH),f.at(64,0,-13)));

        for(int[] at:new int[][]{{-77,-64},{77,-64},{-77,-41},{77,-41},{-77,-18},{77,-18},{-77,30},{-32,-1},{77,-1},{-32,56},{78,56}}) pole(f,at[0],at[1],6,"stall_post","floodlight");
        for(int[] at:new int[][]{{-34,-41},{34,-41},{-18,-1},{38,-1},{-32,24},{78,24},{36,57}}) pole(f,at[0],at[1],5,"stall_post","loudspeaker");
    }
    /** The drum tower with wires of lanterns to all sides, and room to dance around it. */
    private void dance(Frame f) {
        var middle=f.turned(DANCE_X,0,DANCE_Z,Direction.NORTH);
        yagura(middle,13);
        for(int side=-1;side<=1;side+=2) {
            for(int i=3;i<15;i++) put(middle,0,4,side*i,"lantern_string",Direction.EAST);
            pole(middle,0,side*15,4,"yagura_post","lantern_pole");
            for(int x=-8;x<=8;x+=16) {
                pole(middle,x,side*14,4,"yagura_post","lantern_pole");
                nobori(middle,x+(x<0?-1:1),side*14,"festival");
            }
            for(int x=-6;x<=6;x++) if(Math.abs(x)>1 && Math.abs(x)!=4) put(middle,x,0,side*17,"festival_bench",side<0?Direction.SOUTH:Direction.NORTH);
        }
    }
    /** Everything looks towards the launch site: mats in front, benches behind them, and a stand with steps at the back, so that nobody blocks the view. */
    private void seats(Frame f) {
        for(int x=-28;x<=76;x++) {
            boolean aisle=Math.floorMod(x,13)==0 || Math.abs(x)<=1;
            if(aisle) continue;
            for(int z=38;z<=54;z++) {
                // Families spread sheets of four by three.
                int column=Math.floorMod(x,13),row=(z-38)/4;
                if((z-38)%4==3 || column%5==0) continue;
                put(f,x,0,z,(Math.floorDiv(x,13)*3+column/5+row)%3==0?"straw_mat":"blue_sheet");
            }
            for(int z=22;z<=34;z+=2) put(f,x,0,z,"spectator_bench",Direction.SOUTH);
        }
        // The stand rises towards the back. Two halves with the way to the seats between them.
        for(int half=0;half<2;half++) {
            int left=half==0?-28:4,right=half==0?-4:76;
            for(int x=left;x<=right;x++) {
                boolean steps=Math.floorMod(x,13)==0 && x>left+1 && x<right-1;
                for(int tier=0;tier<7;tier++) {
                    int z=16-2*tier;
                    for(int deep=0;deep<2;deep++) for(int y=0;y<=tier;y++) put(f.at(x,y,z-deep),Blocks.SPRUCE_PLANKS.defaultBlockState());
                    if(steps) {
                        if(tier<6) put(f.at(x,tier+1,z-1),Blocks.SPRUCE_SLAB.defaultBlockState());
                    } else put(f,x,tier+1,z,"spectator_bench",Direction.SOUTH);
                }
                if(steps) put(f.at(x,0,17),Blocks.SPRUCE_SLAB.defaultBlockState());
                // Red and white cloth hides the back of it.
                for(int y=0;y<7;y++) put(f,x,y,2,"red_white_curtain",Direction.NORTH);
                put(f,x,7,3,"yagura_railing",Direction.NORTH);
            }
            for(int tier=0;tier<7;tier++) for(int deep=0;deep<2;deep++) {
                put(f,left,tier+1,16-2*tier-deep,"yagura_railing",Direction.WEST);
                put(f,right,tier+1,16-2*tier-deep,"yagura_railing",Direction.EAST);
            }
            for(int x=left;x<=right;x+=half==0?12:18) pole(f,x,1,8,"yagura_post","lantern_pole");
        }
        for(int x=-30;x<=78;x++) put(f,x,0,58,Math.floorMod(x,3)==2?"traffic_cone":"barricade",Direction.NORTH);
        for(int x=-20;x<=72;x+=23) { put(f,x,0,56,"fire_buckets");put(f,x+2,0,56,"trash_bins"); }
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
    }
}
