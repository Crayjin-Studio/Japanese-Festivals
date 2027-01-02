package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** The visitors' ground as it was built up to version 0.8.5. Worlds may hold one that is only half there, and the other half has to fit. */
final class Earlier extends Grounds {
    private static final int STALLS=48;
    /** Middle of the dance ground. */
    private static final int DANCE_X=-56,DANCE_Z=22;
    /** Streets of stalls, from one side to the other. */
    private static final int[] STREETS={-58,-35};

    /** What the ground is made of. */
    @Override BlockState floor(int x,int z,RandomSource r) {
        boolean path=Math.abs(x)<=4 && z<-4 || z>=-9 && z<=-3 && Math.abs(x)<=78 || Math.abs(x)<=1 && z>=-3 && z<=57;
        for(int street:STREETS) path|=z>=street && z<=street+10 && Math.abs(x)<=74;
        double ring=Math.hypot(x-DANCE_X,z-DANCE_Z);
        path|=ring>=8.5 && ring<13.5;
        if(path) return (r.nextInt(6)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState();
        return (ring<8.5 && r.nextInt(3)==0?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK).defaultBlockState();
    }

    /** Striped roof on four posts with the word on the front. Covers x -2..2 and z -1..depth-1. */
    @Override void tent(Frame f,String cloth,String word,int depth) {
        for(int x=-2;x<=2;x++) for(int z=0;z<depth;z++) {
            boolean post=Math.abs(x)==2 && (z==0 || z==depth-1);
            put(f.at(x,2,z),state(cloth+"_canopy",f.front()).setValue(Decor.Canopy.TIER,Math.min(2,depth-1-z)).setValue(Decor.Canopy.POST,post));
            if(post) for(int y=0;y<2;y++) put(f,x,y,z,"stall_post");
        }
        for(int x=-2;x<=2;x++) put(f.at(x,2,-1),state(word+"_noren",f.front()).setValue(Decor.Noren.PART,2-x));
        for(int x=-2;x<=2;x+=4) put(f,x,1,-1,x<0?"red_festival_lantern":"white_festival_lantern");
    }

    @Override void stall(Frame f,Stall kind,RandomSource r) {
        tent(f,kind.cloth,kind.word,kind.depth());
        String counter=kind.ordinal()%2==0?"red_stall_counter":"blue_stall_counter";
        switch(kind) {
            case GOLDFISH -> {
                for(int x=-1;x<=1;x++) for(int z=0;z<2;z++) put(f.at(x,0,z),Fair.block("goldfish_tank").defaultBlockState());
                people.add(new Post(kind.job,f.foot(0,0,2),f.front(),f.at(0,0,0)));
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
                people.add(new Post(kind.job,f.foot(0,0,1),f.front(),f.at(-1,0,2)));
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
                people.add(new Post(kind.job,f.foot(0,0,1),f.front(),f.at(0,0,0)));
            }
        }
        put(f,-1,0,kind.depth(),"red_white_curtain");put(f,0,0,kind.depth(),"red_white_curtain");put(f,1,0,kind.depth(),"red_white_curtain");
    }

    void venue(Frame f,RandomSource r) {
        // Two streets with stalls on both sides. The lots without a stall are places to rest.
        var lots=new ArrayList<int[]>();
        for(int street:STREETS) for(int side=0;side<2;side++) for(int i=0;i<9;i++) for(int half=-1;half<=1;half+=2) lots.add(new int[]{half*(9+7*i),side==0?street+11:street-1,side});
        Collections.shuffle(lots,new Random(r.nextLong()));
        var kinds=new ArrayList<>(List.of(Stall.values()).subList(0,8));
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
}
