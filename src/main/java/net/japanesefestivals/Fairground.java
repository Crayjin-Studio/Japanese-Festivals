package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.util.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/**
 * The visitors' ground of a large firework festival. No two are alike: the streets of stalls are laid out in one of several ways, and so is the place from where people watch.
 * Either half may be mirrored, and lanterns, cloth and flags follow a theme of their own. The entrance is at the front, and everybody looks to the back.
 */
final class Fairground extends Grounds {
    /** An avenue with one street across, several streets side by side, or streets that lead away from the drum tower. */
    enum Town { AVENUE,STREETS,SQUARE }
    /** A bank of earth, a pond, or a lawn with a stage. */
    enum View { BANK,WATER,STAGE }
    private static final int W=RIGHT-LEFT+1,D=BACK-FRONT+1;
    private static final int GRASS=0,PATH=1,WORN=2;
    /** Where the town ends and the seats begin: the middle of the way between them. */
    private static final int WALK=-5;
    final Town town;
    final View view;
    /** Which side is which. */
    private final int m;
    private final Frame f;
    private final RandomSource r;
    private final byte[] ground=new byte[W*D],high=new byte[W*D];
    private final boolean[] busy=new boolean[W*D];
    private final double swell;
    /** Middle of the dance. */
    BlockPos dance=BlockPos.ZERO;

    private record Lane(int x1,int z1,int x2,int z2,int half,int stalls) { boolean along() { return z1==z2; } }
    /** Sides of a lane that have stalls: towards the front or the left, towards the back or the right. */
    private static final int NONE=0,FORE=1,AFT=2,BOTH=3;
    private final List<Lane> lanes=new ArrayList<>();

    // ---- theme ----

    private final String[] strings;
    private final String cloth;
    private final boolean paper;
    private final int tall;

    Fairground(Frame f,long seed) { this(f,seed,null,null); }
    Fairground(Frame f,long seed,Town town,View view) {
        this.f=f;
        r=RandomSource.create(seed);
        r.nextInt();
        int roll=r.nextInt(9);
        this.town=town!=null?town:Town.values()[roll/3];
        this.view=view!=null?view:View.values()[roll%3];
        m=r.nextBoolean()?1:-1;
        swell=r.nextDouble()*100;
        strings=new String[][]{{"red_lantern_string"},{"lantern_string","red_lantern_string"},{"white_lantern_string","red_lantern_string"},{"bulb_string","red_lantern_string"},{"white_lantern_string"},{"lantern_string","bulb_string"}}[r.nextInt(6)];
        cloth=r.nextInt(3)==0?"blue_white_curtain":"red_white_curtain";
        // At Tanabata paper hangs over the streets.
        paper=r.nextInt(5)<2;
        tall=paper?5:4;
        plan();
    }

    // ---- the ground ----

    private static int at(int x,int z) { return x-LEFT+(z-FRONT)*W; }
    private static boolean in(int x,int z) { return x>=LEFT && x<=RIGHT && z>=FRONT && z<=BACK; }
    /** Height of the floor at a place. */
    private int y(int x,int z) { return in(x,z)?high[at(x,z)]:0; }
    private boolean free(int x1,int z1,int x2,int z2) {
        for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++) for(int z=Math.min(z1,z2);z<=Math.max(z1,z2);z++) if(!in(x,z) || Math.abs(x)>77 || z<-69 || busy[at(x,z)]) return false;
        return true;
    }
    private void take(int x1,int z1,int x2,int z2) { for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++) for(int z=Math.min(z1,z2);z<=Math.max(z1,z2);z++) if(in(x,z)) busy[at(x,z)]=true; }
    private double wave(double x,double z) { return Math.sin(x*.37+swell+1.3*Math.sin(z*.21))+Math.sin(z*.43+swell*2+1.1*Math.sin(x*.17)); }
    /** Paints around a line. Feet have worn the edges away, so no border is straight. */
    private void tread(double x1,double z1,double x2,double z2,double half,int kind) {
        double dx=x2-x1,dz=z2-z1,long2=Math.max(1e-6,dx*dx+dz*dz);
        for(int x=(int)(Math.min(x1,x2)-half-3);x<=Math.max(x1,x2)+half+3;x++) for(int z=(int)(Math.min(z1,z2)-half-3);z<=Math.max(z1,z2)+half+3;z++) {
            if(!in(x,z)) continue;
            double t=Mth.clamp(((x-x1)*dx+(z-z1)*dz)/long2,0,1),off=Math.max(Math.abs(x-x1-t*dx),Math.abs(z-z1-t*dz))-half-.45*wave(x,z);
            int i=at(x,z);
            if(off<=.4) ground[i]=(byte)kind;
            else if(off<=2 && ground[i]==GRASS) ground[i]=WORN;
        }
    }
    private void lane(int x1,int z1,int x2,int z2,int half,int stalls) {
        var lane=new Lane(Math.min(x1,x2),Math.min(z1,z2),Math.max(x1,x2),Math.max(z1,z2),half,stalls);
        lanes.add(lane);
        tread(x1,z1,x2,z2,half,PATH);
        if(lane.along()) take(lane.x1,z1-half,lane.x2,z1+half);else take(x1-half,lane.z1,x1+half,lane.z2);
    }
    @Override BlockState floor(int x,int z,RandomSource dice) {
        // Patches, not single cells: that is how feet wear down a meadow.
        double patch=wave(x*1.7+31,z*1.7)+.5*dice.nextDouble();
        return (switch(ground[at(x,z)]) {
            case PATH -> patch>1.75?Blocks.COARSE_DIRT:Blocks.DIRT_PATH;
            case WORN -> patch>.9?Blocks.DIRT_PATH:patch>.2?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK;
            default -> patch>2.1?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK;
        }).defaultBlockState();
    }

    private void plan() {
        gate();
        lane(0,FRONT,0,WALK,3,town==Town.SQUARE?NONE:BOTH);
        lane(-73,WALK,73,WALK,2,FORE);
        // What the town leaves free belongs to the staff, near the seats.
        staff(m*62,-9);
        switch(town) {
            case AVENUE -> {
                lane(-74,-48,74,-48,3,BOTH);
                square(m*46,-25,11);
                lane(0,-25,m*35,-25,2,BOTH);
                lane(0,-26,-m*74,-26,3,BOTH);
                lane(-m*72,-48,-m*72,WALK,2,NONE);
            }
            case STREETS -> {
                for(int z:new int[]{-57,-40,-23}) lane(0,z,m*74,z,3,BOTH);
                lane(m*38,-57,m*38,WALK,2,NONE);
                square(-m*42,-36,14);
                lane(-m*28,-36,0,-36,2,BOTH);
                lane(-m*42,-22,-m*42,WALK,2,BOTH);
                lane(-m*56,-36,-m*74,-36,2,BOTH);
            }
            case SQUARE -> {
                square(0,-36,13);
                lane(13,-36,74,-36,3,BOTH);
                lane(-13,-36,-74,-36,3,BOTH);
                lane(m*46,-62,m*46,WALK,3,BOTH);
                lane(-m*36,-36,-m*36,WALK,2,BOTH);
                lane(-m*58,-62,-m*58,-36,2,BOTH);
                lane(0,-58,m*46,-58,2,BOTH);
                lane(0,-58,-m*58,-58,2,BOTH);
            }
        }
        for(var lane:lanes) stalls(lane);
        for(var lane:lanes) lights(lane);
        fill();
        seated=Math.min(seated,seats);seats=seated+WATCHING;
        switch(view) { case BANK -> bank();case WATER -> water();default -> stage(); }
        fence();
        paths();
        strollers();
    }

    // ---- the town ----

    /** The way in, with a word over it and a wall of lanterns on both sides. */
    private void gate() {
        int style=r.nextInt(3),wide=6;
        Block post=style==0?Blocks.DARK_OAK_LOG:style==1?Blocks.STRIPPED_SPRUCE_LOG:Blocks.BAMBOO_BLOCK,beam=style==0?Blocks.DARK_OAK_PLANKS:style==1?Blocks.SPRUCE_PLANKS:Blocks.BAMBOO_PLANKS,roof=style==1?Blocks.SPRUCE_SLAB:Blocks.DARK_OAK_SLAB;
        for(int side=-1;side<=1;side+=2) {
            for(int z=-69;z<=-67;z+=2) for(int y=0;y<7;y++) put(f.at(side*wide,y,z),post.defaultBlockState());
            for(int y=0;y<6;y++) put(f.at(side*(wide+1),y,-68),post.defaultBlockState());
        }
        for(int x=-wide-1;x<=wide+1;x++) {
            put(f.at(x,7,-68),beam.defaultBlockState());
            for(int z=-69;z<=-67;z++) put(f.at(x,8,z),roof.defaultBlockState());
            if(Math.abs(x)>2) put(f.at(x,6,-68),beam.defaultBlockState());
            if(Math.abs(x)>2 && Math.abs(x)<wide) put(f,x,5,-68,Math.abs(x)%2==1?"red_festival_lantern":"white_festival_lantern");
        }
        String word=List.of("fireworks","fireworks","festival","evening").get(r.nextInt(4));
        for(int x=-2;x<=2;x++) {
            put(f.at(x,6,-69),state(word+"_sign",f.front()).setValue(Decor.Noren.PART,2-x));
            put(f.at(x,6,-67),state(word+"_sign",f.front().getOpposite()).setValue(Decor.Noren.PART,x+2));
            put(f.at(x,6,-68),beam.defaultBlockState());
        }
        int rows=2+r.nextInt(3),length=5+r.nextInt(5);
        for(int side=-1;side<=1;side+=2) {
            for(int i=0;i<length;i++) for(int y=0;y<rows;y++) put(f,side*(wide+3+i),y,-67,"lantern_rack");
            for(int i=0;i<4;i++) nobori(f,side*(wide+4+length+3*i),-68,i%2==0?"fireworks":"festival");
            if(paper) hang(side*3,-68,3);
            take(side*5,-70,side*(wide+length+15),-65);
        }
        for(int k=0;k<2;k++) put(f,m*(wide+2)+k-1,0,-65,"festival_board",Direction.SOUTH);
    }
    /** Two halves of a paper streamer that ends above the heads. */
    private void hang(int x,int z,int y) {
        String name=List.of("pink","blue","yellow").get(r.nextInt(3))+"_streamer";
        for(var half:DoubleBlockHalf.values()) put(f.at(x,half==DoubleBlockHalf.UPPER?y+1:y,z),state(name,f.front()).setValue(Decor.Nobori.HALF,half));
    }

    /** Cell of a turned frame in the coordinates of the ground. */
    private static int[] cell(int x,int z,Direction d,int u,int v) {
        return switch(d) { case SOUTH -> new int[]{x-u,z-v};case EAST -> new int[]{x-v,z+u};case WEST -> new int[]{x+v,z-u};default -> new int[]{x+u,z+v}; };
    }
    private boolean fits(int x,int z,Direction d,int left,int right,int front,int back) { int[] a=cell(x,z,d,left,front),b=cell(x,z,d,right,back);return free(a[0],a[1],b[0],b[1]); }
    private void take(int x,int z,Direction d,int left,int right,int front,int back) { int[] a=cell(x,z,d,left,front),b=cell(x,z,d,right,back);take(a[0],a[1],b[0],b[1]); }

    private final Deque<Stall> deck=new ArrayDeque<>();
    private int trades;
    private static final int TRADES=66;
    private Stall next() {
        if(deck.isEmpty()) {
            var all=new ArrayList<>(List.of(Stall.values()));
            all.addAll(List.of(Stall.TAKOYAKI,Stall.YAKISOBA,Stall.SHAVED_ICE));
            Collections.shuffle(all,new Random(r.nextLong()));
            deck.addAll(all);
        }
        return deck.remove();
    }
    /** Shoulder to shoulder along both sides of a lane. Here and there a lot stays open, for people who want to sit down. */
    private void stalls(Lane lane) {
        for(int side=0;side<2;side++) {
            if((lane.stalls>>side&1)==0) continue;
            boolean along=lane.along();
            int line=(along?lane.z1:lane.x1)+(side==0?-lane.half-1:lane.half+1),from=along?lane.x1:lane.z1,to=along?lane.x2:lane.z2;
            var face=along?side==0?Direction.SOUTH:Direction.NORTH:side==0?Direction.EAST:Direction.WEST;
            for(int s=from+2;s<=to-1;s++) {
                int x=along?s:line,z=along?line:s;
                var kind=next();
                if(!fits(x,z,face,-3,3,0,kind.depth())) {
                    deck.addLast(kind);
                    continue;
                }
                take(x,z,face,-2,2,0,kind.depth());
                for(int u=-3;u<=3;u++) { int[] c=cell(x,z,face,u,0);if(ground[at(c[0],c[1])]==GRASS) ground[at(c[0],c[1])]=WORN; }
                if(trades<TRADES && r.nextInt(9)>0) { stall(f.turned(x,0,z,face),kind,r);trades++; }
                else { deck.addLast(kind);rest(x,z,face); }
                s+=5;
            }
        }
    }
    /** A tent with tables, or benches under a tree. */
    private void rest(int x,int z,Direction face) {
        var g=f.turned(x,0,z,face);
        if(r.nextBoolean()) {
            tent(g,"white","plain",3);
            for(int k=-1;k<=1;k++) {
                put(g,k,0,1,"folding_table");
                bench(g,k,0,2,Direction.NORTH,"folding_chair",.75f);
                if(k!=0) bench(g,k,0,0,Direction.SOUTH,"folding_chair",.6f);
                if(r.nextInt(2)==0) put(g,k,1,1,List.of("takoyaki","yakisoba","ramune","karaage","shaved_ice_blue").get(r.nextInt(5)));
            }
        } else {
            for(int k=0;k<2;k++) bench(g,k-1,0,0,Direction.NORTH,"festival_bench",.7f);
            put(g,2,0,0,"trash_bins");
            tree(g.at(0,0,2),3);
        }
    }
    /** A seat, and perhaps somebody on it. */
    private void bench(Frame g,int x,int y,int z,Direction local,String name,float share) {
        put(g,x,y,z,name,local);
        if(r.nextFloat()<share) sit(Guest.Way.BENCH,g.spot(x,y+.48,z),g.side(local),g.at(x,y,z));
    }
    private int seated;
    /** How many may sit, first in the town and then also in front of the sky. */
    private int seats=46;
    private static final int WATCHING=124;
    private void sit(Guest.Way way,net.minecraft.world.phys.Vec3 at,Direction face,BlockPos on) {
        if(seated++<seats) guests.add(new Guest.Visit(way,at,face.toYRot()+24*(r.nextFloat()-.5f),on,List.of()));
    }
    /** A small tree that gives shade. */
    private void tree(BlockPos foot,int trunk) {
        int kind=r.nextInt(5);
        var leaves=(kind<2?Blocks.OAK_LEAVES:kind==2?Blocks.AZALEA_LEAVES:kind==3?Blocks.BIRCH_LEAVES:Blocks.DARK_OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        int top=trunk+r.nextInt(2);
        for(int y=top-1;y<=top+2;y++) {
            int wide=y<=top+1?2:1;
            for(int x=-wide;x<=wide;x++) for(int z=-wide;z<=wide;z++) {
                var p=foot.offset(x,y,z);
                boolean corner=Math.abs(x)==wide && Math.abs(z)==wide;
                if(corner && (wide==1 || y!=top || r.nextInt(3)==0) || blocks.containsKey(p)) continue;
                put(p,leaves);
            }
        }
        for(int y=0;y<=top;y++) put(foot.above(y),(kind==3?Blocks.BIRCH_LOG:kind==4?Blocks.DARK_OAK_LOG:Blocks.OAK_LOG).defaultBlockState());
    }

    private void post(int x,int y,int z,int tall,String top) {
        if(blocks.containsKey(f.at(x,y,z))) return;
        for(int i=0;i<tall;i++) put(f,x,y+i,z,"festival_pole");
        put(f,x,y+tall,z,top);
    }
    private int knot;
    /** Lights on a wire over a lane, with paper below them on some days. */
    private void lights(Lane lane) {
        boolean along=lane.along();
        int from=along?lane.x1:lane.z1,to=along?lane.x2:lane.z2,c=along?lane.z1:lane.x1,out=lane.half+1;
        String light=strings[knot++%strings.length];
        for(int s=from+3;s<=to-3;s++) {
            int ax=along?s:c-out,az=along?c-out:s,bx=along?s:c+out,bz=along?c+out:s;
            if(az>=WALK+3 || !open(ax,az) || !open(bx,bz)) continue;
            post(ax,0,az,tall,"lantern_pole");post(bx,0,bz,tall,"lantern_pole");
            busy[at(ax,az)]=busy[at(bx,bz)]=true;
            for(int k=-out+1;k<out;k++) put(f,along?s:c+k,tall,along?c+k:s,light,along?Direction.EAST:Direction.NORTH);
            if(paper) for(int k=-1;k<=1;k+=2) hang(along?s:c+k,along?c+k:s,tall-2);
            if(strings.length>1 && r.nextInt(2)==0) light=strings[knot++%strings.length];
            s+=along || lane.half>2?6:9;
        }
    }
    private boolean open(int x,int z) { return in(x,z) && !busy[at(x,z)] && !blocks.containsKey(f.at(x,0,z)) && !blocks.containsKey(f.at(x,2,z)); }

    /** The drum tower in the middle of its square. Lanterns hang from its roof to all sides, and people dance around it. */
    private void square(int x,int z,int ring) {
        tread(x,z,x,z,ring+1,PATH);
        int a=ring;
        for(int side=-1;side<=1;side+=2) { lane(x-a,z+side*a,x+a,z+side*a,2,side<0?FORE:AFT);lane(x+side*a,z-a,x+side*a,z+a,2,side<0?FORE:AFT); }
        take(x-a-2,z-a-2,x+a+2,z+a+2);
        var g=f.turned(x,0,z,Direction.NORTH);
        dance=new BlockPos(x,0,z);
        yagura(g,0);
        // Two wires to every side, from under the roof to poles at the edge of the dance
        int end=a-3;
        for(int side=-1;side<=1;side+=2) for(int off=-3;off<=3;off+=6) {
            for(int i=4;i<end;i++) { put(g,side*i,5,off,strings[0]);put(g,off,5,side*i,strings[0],Direction.EAST); }
            for(int[] p:new int[][]{{side*end,off},{off,side*end}}) { for(int y=0;y<5;y++) put(g,p[0],y,p[1],"festival_pole");put(g,p[0],5,p[1],"lantern_pole"); }
        }
        for(int sx=-1;sx<=1;sx+=2) for(int sz=-1;sz<=1;sz+=2) {
            for(int i=0;i<(end>8?2:1);i++) bench(g,sx*(end-i),0,sz*end,sz<0?Direction.SOUTH:Direction.NORTH,"festival_bench",.6f);
            nobori(g,sx*end,sz*(end-2),"festival");
        }
        int[] rings=end>9?new int[]{5,8}:new int[]{5,7};
        for(int k=0;k<2;k++) for(int i=0,n=k==0?8:13;i<n;i++) {
            var edge=g.at(rings[k],0,0);
            guests.add(new Guest.Visit(Guest.Way.DANCE,g.spot(rings[k],0,0),360f*(i+.3f*r.nextFloat())/n,g.at(0,3,0),List.of(g.origin(),edge)));
        }
        // Some only watch.
        for(int i=0;i<9;i++) {
            double turn=Math.TAU*(i+.6*r.nextDouble())/9,far=end+.9;
            double u=far*Math.cos(turn),v=far*Math.sin(turn);
            var at=g.spot(u,0,v);
            var to=g.spot(0,0,0).subtract(at);
            if(!blocks.containsKey(BlockPos.containing(at))) guests.add(Guest.Visit.stand(at,(float)Math.toDegrees(Math.atan2(to.z,to.x))-90,g.at(0,3,0)));
        }
    }
    /** Headquarters, first aid and everything with a cable. A pyrotechnician sells to the visitors. */
    private void staff(int x,int z) {
        take(x-10,z-6,x+10,z+1);
        for(int i=-1;i<=1;i++) {
            var g=f.turned(x+6*i,0,z,Direction.SOUTH);
            tent(g,"white",i==0?"headquarters":"plain",3);
            for(int k=-1;k<=1;k++) {
                put(g,k,0,0,i==0?"wooden_stall_counter":"folding_table");
                if(i!=0) bench(g,k,0,1,Direction.NORTH,"folding_chair",.3f);
            }
            put(g,2,0,1,i==0?"cooler_box":"fire_buckets",Direction.EAST);
        }
        people.add(new Post("pyrotechnician",f.foot(x,0,z-1),f.side(Direction.SOUTH),f.at(x,0,z)));
        put(f,x+9,0,z-3,"generator",Direction.EAST);put(f,x-9,0,z-3,"drink_crates",Direction.EAST);put(f,x-9,0,z-2,"drink_crates",Direction.EAST);
    }

    /** Whatever finds a place between the rows: trees, tables, stacks of casks, and lamps for the work behind the stalls. */
    private void fill() {
        for(int[] p:new int[][]{{-77,-60},{77,-60},{-77,-34},{77,-34},{-77,-12},{77,-12}}) if(open(p[0],p[1])) { pole(f,p[0],p[1],6,"stall_post","floodlight");busy[at(p[0],p[1])]=true; }
        int trees=0,sets=0,casks=0,speakers=0;
        for(int n=0;n<900;n++) {
            int x=-74+r.nextInt(149),z=-66+r.nextInt(58);
            if(n%5==0 && sets<7 && free(x-2,z-2,x+2,z+2)) {
                // A table for a family
                for(int k=0;k<2;k++) {
                    put(f,x+k,0,z,"folding_table");
                    bench(f,x+k,0,z-1,Direction.SOUTH,"folding_chair",.7f);bench(f,x+k,0,z+1,Direction.NORTH,"folding_chair",.7f);
                    if(r.nextBoolean()) put(f,x+k,1,z,List.of("takoyaki","ramune","yakisoba","ikayaki").get(r.nextInt(4)));
                }
                take(x-2,z-2,x+3,z+2);sets++;
            } else if(n%5==1 && trees<26 && free(x-1,z-1,x+1,z+1)) {
                tree(f.at(x,0,z),4);take(x-2,z-2,x+2,z+2);trees++;
            } else if(n%5==2 && casks<3 && free(x-2,z-1,x+2,z+1)) {
                for(int k=-2;k<=2;k++) for(int y=0;y<(Math.abs(k)==2?1:Math.abs(k)==1?2:3);y++) put(f,x+k,y,z,"sake_cask",z>-36?Direction.NORTH:Direction.SOUTH);
                take(x-2,z-1,x+2,z+1);casks++;
            } else if(n%5==3 && speakers<6 && free(x,z,x,z)) { pole(f,x,z,5,"stall_post","loudspeaker");take(x-1,z-1,x+1,z+1);speakers++; }
            else if(n%5==4 && n<260 && free(x,z,x,z)) { put(f,x,0,z,List.of("gas_cylinder","cooler_box","drink_crates","trash_bins","fire_buckets","generator").get(r.nextInt(6)),Direction.from2DDataValue(r.nextInt(4)));busy[at(x,z)]=true; }
        }
    }

    // ---- the seats ----

    private static final String[] SHEETS={"blue_sheet","blue_sheet","blue_sheet","pink_sheet","green_sheet","straw_mat"};
    /** Families on their sheets, with what they brought along. Most come early, so there are more sheets than people. */
    private void picnic(int x1,int x2,int z1,int z2,float dense) {
        for(int z=z1;z<z2;) {
            int deep=Math.min(z2-z,2+r.nextInt(2));
            for(int x=x1+r.nextInt(2);x<x2;) {
                int wide=2+r.nextInt(3);
                if(x+wide>x2+1) break;
                int y=y(x,z);
                boolean level=free(x,z,x+wide-1,z+deep-1);
                for(int i=0;i<wide && level;i++) for(int k=0;k<deep && level;k++) level=y(x+i,z+k)==y;
                if(level && r.nextFloat()<dense) {
                    String sheet=SHEETS[r.nextInt(SHEETS.length)];
                    int company=0;
                    boolean there=r.nextFloat()<(view==View.WATER?.34f:.22f)*(Math.abs(x)<46?1.3f:.6f);
                    for(int i=0;i<wide;i++) for(int k=0;k<deep;k++) {
                        put(f,x+i,y,z+k,sheet);
                        if(there && company<4 && r.nextInt(2)==0) { company++;sit(Guest.Way.FLOOR,f.spot(x+i+.3*(r.nextFloat()-.5),y+.03,z+k+.2*(r.nextFloat()-.5)),f.side(Direction.SOUTH),f.at(x+i,y,z+k)); }
                    }
                    take(x,z,x+wide-1,z+deep-1);
                    if(r.nextInt(4)==0 && free(x+wide,z,x+wide,z)) put(f,x+wide,y,z,List.of("cooler_box","ramune","takoyaki","karaage","drink_crates","yakisoba").get(r.nextInt(6)),Direction.SOUTH);
                }
                x+=wide+1+r.nextInt(2);
            }
            z+=deep+1;
        }
    }
    private void raise(int x,int z,int y) {
        high[at(x,z)]=(byte)y;
        for(int k=0;k<y;k++) put(f.at(x,k,z),(k==y-1?Blocks.GRASS_BLOCK:Blocks.DIRT).defaultBlockState());
    }
    /** A dyke with a path along its top, and steps of grass down to the lawn. From every one of them the sky is free. */
    private void bank() {
        int[] profile={1,2,3,4,5,5,5,5,5,4,4,4,4,3,3,3,3,2,2,2,2,1,1,1,1};
        int first=-2;
        int[] ways=r.nextBoolean()?new int[]{-60,-30,0,30,60}:new int[]{-46,0,46};
        for(int x=-76;x<=76;x++) for(int i=0;i<profile.length;i++) {
            // It ends in a round slope on both sides.
            int y=Math.min(profile[i],(int)((77-Math.abs(x))*.8+.4*wave(x,i)));
            if(y>0) raise(x,first+i,y);
        }
        var step=(r.nextBoolean()?Blocks.STONE_BRICK_STAIRS:Blocks.SPRUCE_STAIRS).defaultBlockState();
        for(int way:ways) for(int x=way-1;x<=way+1;x++) {
            for(int z=first-1;z<4;z++) if(y(x,z+1)>y(x,z)) put(f.at(x,y(x,z),z),step.setValue(StairBlock.FACING,f.side(Direction.SOUTH)));
            for(int z=5;z<first+profile.length+1;z++) if(y(x,z-1)>y(x,z)) put(f.at(x,y(x,z),z),step.setValue(StairBlock.FACING,f.side(Direction.NORTH)));
        }
        for(int x=-70;x<=70;x++) for(int z=4;z<=5;z++) if(y(x,z)==5) put(f.at(x,4,z),(r.nextInt(5)==0?Blocks.COARSE_DIRT:Blocks.DIRT_PATH).defaultBlockState());
        // Lanterns on the top, which everybody in the town sees against the sky
        int gap=6;
        for(int x=-66;x<=66;x+=gap) {
            post(x,5,3,3,"lantern_pole");
            if(x<66) for(int k=1;k<gap;k++) put(f,x+k,8,3,strings[0]);
            take(x,3,x,3);
        }
        lane(-68,4,68,4,1,NONE);
        for(int way:ways) lane(way,WALK,way,56,1,NONE);
        for(int i=0;i<9;i++) { int x=-64+16*i;if(free(x,6,x+1,6)) for(int k=0;k<2;k++) bench(f,x+k,5,6,Direction.SOUTH,"festival_bench",.8f); }
        for(int tier=0;tier<4;tier++) picnic(-72,73,8+4*tier,11+4*tier,.62f);
        lane(-72,25,72,25,1,NONE);
        picnic(-74,75,28,55,.6f);
    }
    /** A pond that doubles every shell. People sit on decks above the shore and on the lawn behind it. */
    private void water() {
        double phase=r.nextDouble()*7;
        for(int x=-78;x<=78;x++) for(int z=24;z<=57;z++) {
            double shore=33+2.6*Math.sin(x*.07+phase)+1.3*Math.sin(x*.19+phase*2),far=56-.9*Math.sin(x*.11),u=Math.abs(x)/76.;
            double in=Math.min(z-shore,far-z)-Math.max(0,u-.72)*48;
            if(in<-1.2) continue;
            take(x,z,x,z);
            ground[at(x,z)]=GRASS;
            if(in<0) { if(r.nextInt(5)<3) put(f.at(x,-1,z),(r.nextInt(3)==0?Blocks.ANDESITE:r.nextInt(3)==0?Blocks.COBBLESTONE:Blocks.STONE).defaultBlockState());continue; }
            int deep=in<2.5?1:in<6?2:3;
            for(int k=1;k<=deep;k++) put(f.at(x,-k,z),Blocks.WATER.defaultBlockState());
            put(f.at(x,-deep-1,z),(r.nextInt(3)==0?Blocks.GRAVEL:r.nextInt(3)==0?Blocks.CLAY:Blocks.SAND).defaultBlockState());
            // Lanterns drift on the water among the lilies.
            if(in>1.5 && r.nextInt(34)==0) put(f,x,0,z,r.nextInt(3)==0?"white_festival_lantern":"yellow_festival_lantern",Direction.from2DDataValue(r.nextInt(4)));
            else if(in<4 && r.nextInt(9)==0) put(f.at(x,0,z),Blocks.LILY_PAD.defaultBlockState());
            if(deep>1 && fish.size()<14 && r.nextInt(70)==0) fish.add(f.at(x,-2,z));
        }
        // Jetties
        for(int x0:r.nextBoolean()?new int[]{0}:new int[]{-34,34}) {
            for(int z=26;z<=44;z++) for(int x=x0-2;x<=x0+2;x++) {
                put(f.at(x,-1,z),Blocks.SPRUCE_PLANKS.defaultBlockState());
                blocks.remove(f.at(x,0,z));
                if(z==44 || Math.abs(x-x0)==2 && z>31 && z%4==2) { if(Math.abs(x-x0)==2) { put(f,x,0,z,"festival_pole");put(f,x,1,z,"lantern_pole"); } else if(z==44) bench(f,x,0,43,Direction.SOUTH,"festival_bench",.9f); }
            }
            lanes.add(new Lane(x0,WALK,x0,40,1,NONE));
            tread(x0,WALK,x0,25,1,PATH);
            take(x0-1,WALK,x0+1,40);
        }
        if(lanes.stream().noneMatch(l->l.x1==0 && l.x2==0 && l.z2>0)) lane(0,WALK,0,18,1,NONE);
        lane(-72,18,72,18,1,NONE);
        // Decks with mats, which cost a little more
        for(int x=-70;x<=62;x+=10+r.nextInt(3)) {
            if(!free(x,21,x+8,26)) continue;
            for(int u=0;u<9;u++) for(int v=0;v<6;v++) {
                put(f.at(x+u,0,21+v),Blocks.SPRUCE_PLANKS.defaultBlockState());
                boolean edge=u==0 || u==8;
                if(edge && v<5 || v==0 && Math.abs(u-4)>1) put(f,x+u,1,21+v,"yagura_railing",v==0 && !edge?Direction.NORTH:u==0?Direction.WEST:Direction.EAST);
                else if(v>0) {
                    put(f,x+u,1,21+v,"straw_mat");
                    if(r.nextInt(6)==0) sit(Guest.Way.FLOOR,f.spot(x+u,1.07,21+v),f.side(Direction.SOUTH),f.at(x+u,1,21+v));
                }
                if(v==0) put(f,x+u,0,20,Math.abs(u-4)>1?cloth:"straw_mat",Direction.NORTH);
            }
            for(int u=3;u<=5;u++) put(f.at(x+u,0,20),Blocks.SPRUCE_SLAB.defaultBlockState());
            for(int u=0;u<=8;u+=8) { put(f,x+u,1,26,"festival_pole");put(f,x+u,2,26,"lantern_pole"); }
            take(x-1,20,x+9,26);
        }
        picnic(-74,75,-1,17,.5f);
        for(int n=0,trees=0;n<200 && trees<7;n++) { int x=-74+r.nextInt(149),z=r.nextInt(17);if(free(x-1,z-1,x+1,z+1)) { tree(f.at(x,0,z),4);take(x-1,z-1,x+1,z+1);trees++; } }
    }
    /** Small stands for those who paid, a lawn for everybody else, and a stage at its side. */
    private void stage() {
        int[] middles=r.nextBoolean()?new int[]{-m*50,-m*18,m*20}:new int[]{-m*44,m*12};
        for(int c:middles) {
            int half=11;
            if(!free(c-half-1,-1,c+half+1,9)) continue;
            for(int x=c-half;x<=c+half;x++) {
                boolean steps=Math.abs(x-c)<=1;
                for(int tier=0;tier<4;tier++) {
                    int z=7-2*tier;
                    for(int k=0;k<2;k++) for(int y=0;y<=tier;y++) put(f.at(x,y,z-k),Blocks.SPRUCE_PLANKS.defaultBlockState());
                    if(steps) put(f.at(x,tier,z+1),Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,f.side(Direction.NORTH)));
                    else bench(f,x,tier+1,z,Direction.SOUTH,"spectator_bench",.22f);
                }
                put(f,x,4,0,"yagura_railing",Direction.NORTH);
                for(int y=0;y<4;y++) if(y==2) put(f,x,y,-1,cloth,Direction.NORTH);
            }
            for(int side=-1;side<=1;side+=2) for(int tier=0;tier<4;tier++) for(int k=0;k<2;k++) put(f,c+side*half,tier+1,7-2*tier-k,"yagura_railing",side<0?Direction.WEST:Direction.EAST);
            for(int side=-1;side<=1;side+=2) { post(c+side*(half+1),0,0,6,"lantern_pole");post(c+side*(half+1),0,8,3,"lantern_pole"); }
            for(int x=c-half;x<=c+half;x++) put(f,x,6,0,strings[0]);
            take(c-half-1,-1,c+half+1,9);
        }
        // The stage stands at one side and looks across the lawn.
        var g=f.turned(m*70,0,26,m>0?Direction.WEST:Direction.EAST);
        for(int x=-7;x<=7;x++) for(int z=0;z<6;z++) {
            put(g.at(x,0,z),Blocks.SPRUCE_PLANKS.defaultBlockState());
            if(z==0) put(g,x,0,-1,Math.abs(x)<2?"straw_mat":cloth,Direction.SOUTH);
            if(z==5) for(int y=1;y<5;y++) put(g,x,y,z,cloth);
            put(g.at(x,5,z),(z==0?Blocks.DARK_OAK_SLAB:Blocks.DARK_OAK_PLANKS).defaultBlockState());
        }
        for(int x=-1;x<=1;x++) put(g.at(x,0,-1),Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,g.side(Direction.SOUTH)));
        for(int x=-7;x<=7;x+=14) for(int z=0;z<=5;z+=5) for(int y=1;y<5;y++) put(g,x,y,z,"festival_pole");
        for(int x=-2;x<=2;x++) put(g.at(x,4,0),state("evening_sign",g.front()).setValue(Decor.Noren.PART,2-x));
        for(int x=-6;x<=6;x++) if(Math.abs(x)>2) put(g,x,4,0,x%2==0?"red_festival_lantern":"white_festival_lantern");
        for(int x=-4;x<=4;x+=4) put(g,x,1,3,"taiko");
        people.add(new Post("drummer",g.foot(0,1,4),g.front(),g.at(0,1,3)));
        for(int x=-9;x<=9;x+=18) { for(int y=0;y<3;y++) put(g,x,y,0,"stall_post");put(g,x,3,0,"loudspeaker");put(g,x,0,2,"generator"); }
        int[] a=cell(m*70,26,m>0?Direction.WEST:Direction.EAST,-9,-2),b=cell(m*70,26,m>0?Direction.WEST:Direction.EAST,9,7);
        take(a[0],a[1],b[0],b[1]);
        for(int row=0;row<3;row++) for(int x=-6;x<=6;x++) if(x!=0) {
            int[] c=cell(m*70,26,m>0?Direction.WEST:Direction.EAST,x,-5-2*row);
            if(free(c[0],c[1],c[0],c[1])) { bench(g,x,0,-5-2*row,Direction.SOUTH,"folding_chair",.45f);busy[at(c[0],c[1])]=true; }
        }
        lane(-72,12,72,12,1,NONE);
        for(int x:new int[]{-36,0,36}) if(free(x-1,13,x+1,55)) lane(x,12,x,55,1,NONE);
        lane(0,WALK,0,12,1,NONE);
        lane(-m*66,WALK,-m*66,12,1,NONE);
        for(int n=0,trees=0;n<200 && trees<6;n++) { int x=-74+r.nextInt(149),z=r.nextInt(12);if(free(x-1,z-1,x+1,z+1)) { tree(f.at(x,0,z),4);take(x-1,z-1,x+1,z+1);trees++; } }
        picnic(-74,75,15,55,.58f);
    }
    /** Low lanterns beside the ways between the seats, so that nobody steps on a sheet. */
    private void paths() {
        for(var lane:lanes) {
            if((lane.along()?lane.z1:lane.z2)<=WALK) continue;
            int from=lane.along()?lane.x1:Math.max(lane.z1,WALK+4),to=lane.along()?lane.x2:lane.z2,c=lane.along()?lane.z1:lane.x1;
            for(int s=from+4,n=0;s<to;s+=8,n++) for(int k=0;k<3;k++) {
                int side=(n%2==0?1:-1)*(lane.half+1),x=lane.along()?s+k:c+side,z=lane.along()?c+side:s+k;
                if(!free(x,z,x,z) || blocks.containsKey(f.at(x,y(x,z),z))) continue;
                put(f,x,y(x,z),z,"lantern_pole");
                busy[at(x,z)]=true;
                break;
            }
        }
    }
    private void fence() {
        for(int x=-78;x<=78;x++) put(f,x,0,58,Math.floorMod(x,4)==2?"traffic_cone":"barricade",Direction.NORTH);
        for(int[] p:new int[][]{{-77,20},{77,8},{-77,56},{77,56}}) if(y(p[0],p[1])==0 && !blocks.containsKey(f.at(p[0],0,p[1]))) pole(f,p[0],p[1],6,"stall_post","floodlight");
        for(int x=-70;x<=70;x+=28) for(int k=0;k<2;k++) if(!blocks.containsKey(f.at(x+k,0,57)) && !busy[at(x+k,57)]) put(f,x+k,0,57,k==0?"fire_buckets":"trash_bins");
    }

    // ---- who walks about ----

    private static final int STROLLERS=72;
    /** Everybody wanders from one crossing to the next, sees some of the stalls twice and turns back in the end. */
    private void strollers() {
        var next=new LinkedHashMap<BlockPos,Set<BlockPos>>();
        for(var a:lanes) {
            var on=new TreeSet<BlockPos>(Comparator.<BlockPos>comparingInt(p->a.along()?p.getX():p.getZ()));
            on.add(new BlockPos(a.x1,0,a.z1));on.add(new BlockPos(a.x2,0,a.z2));
            for(var b:lanes) if(a.along()!=b.along()) {
                int x=a.along()?b.x1:a.x1,z=a.along()?a.z1:b.z1;
                if(x>=a.x1 && x<=a.x2 && z>=a.z1 && z<=a.z2 && x>=b.x1 && x<=b.x2 && z>=b.z1 && z<=b.z2) on.add(new BlockPos(x,0,z));
            } else if(a!=b && (a.along()?a.z1==b.z1:a.x1==b.x1)) for(var p:List.of(new BlockPos(b.x1,0,b.z1),new BlockPos(b.x2,0,b.z2)))
                if(p.getX()>=a.x1 && p.getX()<=a.x2 && p.getZ()>=a.z1 && p.getZ()<=a.z2) on.add(p);
            // Long ways have places to turn back.
            var all=new ArrayList<>(on);
            for(int i=1;i<all.size();i++) {
                var p=all.get(i-1);var q=all.get(i);
                int far=p.distManhattan(q),parts=Math.max(1,far/14);
                var last=p;
                for(int k=1;k<=parts;k++) {
                    var step=new BlockPos(p.getX()+(q.getX()-p.getX())*k/parts,0,p.getZ()+(q.getZ()-p.getZ())*k/parts);
                    next.computeIfAbsent(last,n->new LinkedHashSet<>()).add(step);
                    next.computeIfAbsent(step,n->new LinkedHashSet<>()).add(last);
                    last=step;
                }
            }
        }
        var places=new ArrayList<>(next.keySet());
        for(int n=0;n<STROLLERS;n++) {
            // Most of them are among the stalls.
            var here=places.get(r.nextInt(places.size()));
            if(n%4!=0) for(int i=0;i<9 && here.getZ()>=WALK;i++) here=places.get(r.nextInt(places.size()));
            BlockPos before=null;
            var way=new ArrayList<BlockPos>();
            for(int i=0,steps=5+r.nextInt(7);i<=steps;i++) {
                way.add(f.at(here.getX(),y(here.getX(),here.getZ()),here.getZ()));
                var back=before;
                var choice=next.get(here).stream().filter(p->!p.equals(back)).toList();
                if(choice.isEmpty()) break;
                before=here;
                here=choice.get(r.nextInt(choice.size()));
            }
            if(way.size()>1) guests.add(Guest.Visit.walk(way,1.6f));
        }
    }
}
