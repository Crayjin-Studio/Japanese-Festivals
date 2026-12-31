package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.Direction;
import net.japanesefestivals.Festivals.Shell;
import net.japanesefestivals.FanStand.*;
import static net.japanesefestivals.Festivals.Shell.*;

/**
 * The whole show of one night, worked out before the first shell leaves. After the opening, quiet stretches with one shell at a time
 * alternate with swells in which the batteries and the fans on the ground fire together. The climax follows after a moment of darkness.
 * Large shells climb for longer than small ones, so everything here is timed by the moment at which it opens.
 */
final class Programme {
    enum Part { OPENING, INTERLUDE, SWELL, CLIMAX }
    /** Something that leaves the ground at a tick of the show. "Offset" is how far sideways a shell opens. Only fans have dials. */
    record Fire(int at,int x,int z,int kind,long seed,int offset,int[] dials) {
        boolean shell() { return kind>=0; }
        int opens() { return shell()?at+Caliber.of(kind).riseTicks:at; }
    }
    record Stretch(Part part,int from,int to) {}

    /** Shells with a picture, a trick or a sound of their own. They are shown one at a time and never go into a crowd. */
    static final Set<Shell> ODD=EnumSet.of(BEES,SATURN,HEART,KALEIDOSCOPE,WANDERERS,SUNFLOWER,BUTTERFLY,CAT,SMILE,GIANT_SPARKLER,DRAGON,RISING_FLOWERS);
    /** Round flowers that are worth looking at alone, in the largest sizes. */
    private static final List<Shell> GRAND=List.of(SHIRAGIKU,PEONY,CHANGING,DOUBLE_CORE,TRIPLE_CORE,QUAD_CORE,SENRIN,PALM,NISHIKI,WILLOW,SILVER_FALLS,GOLDEN_WEEP);
    /** Flowers that look well in large numbers. */
    private static final List<Shell> CROWD=List.of(SHIRAGIKU,PEONY,CHANGING,DOUBLE_CORE,TRIPLE_CORE,SENRIN,PALM,SILVER_FALLS);
    private static final Set<Shell> SLOW=EnumSet.of(NISHIKI,WILLOW,SILVER_FALLS,GOLDEN_WEEP);
    private static final Caliber[] LAYERS={Caliber.SEVEN,Caliber.TEN,Caliber.FIVE,Caliber.SEVEN,Caliber.TEN,Caliber.FIVE,Caliber.TWENTY};
    static final int ROUNDS=3;

    final List<Fire> fires=new ArrayList<>();
    final List<Stretch> parts=new ArrayList<>();
    final int length;
    private final Random r;
    private final int bearing,row;
    /** How much of the sky a site of this width fills. */
    private final double room;
    private final int[] sides,fans;
    private final Deque<Shell> odd=new ArrayDeque<>(),grand=new ArrayDeque<>(),crowd=new ArrayDeque<>();

    Programme(long seed,int wide,Direction front) {
        r=new Random(seed);
        room=wide==Grounds.WIDE?1:.65;row=Grounds.row(wide);sides=Grounds.sides(wide);fans=Grounds.fans(wide);
        bearing=switch(front) { case EAST -> 90;case SOUTH -> 180;case WEST -> 270;default -> 0; };
        int t=stretch(Part.OPENING,opening(140))+90;
        var ground=new ArrayList<>(List.of(Novelty.Type.STAR_BOUQUET,Novelty.Type.TIGER_TAIL,Novelty.Type.CRACKLE_FLOWERS));
        Collections.shuffle(ground,r);
        for(int i=0;i<ROUNDS;i++) {
            t=stretch(Part.INTERLUDE,interlude(t+100))+40;
            t=stretch(Part.SWELL,swell(t+100,i,ground.get(i)))+70;
        }
        // Everybody has noticed by now that something is about to come.
        length=stretch(Part.CLIMAX,climax(t+150));
        fires.sort(Comparator.comparingInt(Fire::at));
    }
    private int marked;
    private int stretch(Part part,int end) {
        int from=fires.subList(marked,fires.size()).stream().mapToInt(Fire::at).min().orElse(0);
        parts.add(new Stretch(part,from,end));
        marked=fires.size();
        return end;
    }

    // ---- what is fired ----

    private Shell draw(Deque<Shell> bag,Collection<Shell> all) {
        if(bag.isEmpty()) { var mixed=new ArrayList<>(all);Collections.shuffle(mixed,r);bag.addAll(mixed); }
        return bag.remove();
    }
    /** A shell that opens at this moment. */
    private void open(int when,int x,Shell design,Caliber size,int offset) {
        fires.add(new Fire(when-size.riseTicks,x,0,design.ordinal()+32*size.ordinal(),r.nextLong(),offset,null));
    }
    /** Several shells in a row that open at the same moment. */
    private void chord(int when,int count,Shell design,Caliber size) {
        // Next to each other, not on top of each other
        double half=Math.min(size.height*.8+row,31*size.scale*(count-1)/2)*room;
        for(int i=0;i<count;i++) aim(when,count==1?0:(2.*i/(count-1)-1)*half,design,size);
    }
    /** Opens over a place that may lie beyond the end of the row. The tube nearest to it leans the rest of the way. */
    private void aim(int when,double place,Shell design,Caliber size) {
        int x=mortar(Math.clamp(place/row*.75,-1,1));
        open(when,x,design,size,(int)Math.round(place)-x);
    }
    /** The mortar nearest to a place in the row, from -1 to 1. */
    private int mortar(double place) { return (int)Math.round(place*row/4)*4; }
    /** Four rounds of a fan on the ground. */
    private void fan(int when,int stand,Novelty.Type type,Turn turn,int gap,int width) {
        var dials=Dial.fit(new int[]{bearing,0,0,width,type==Novelty.Type.TIGER_TAIL?7:5,Dial.HEIGHT.max,130,turn==Turn.TOGETHER?0:2,gap,turn.ordinal()});
        fires.add(new Fire(when,fans[stand],Grounds.FAN_Z,-1-type.ordinal(),r.nextLong(),0,dials));
    }
    private void wall(int when,Novelty.Type type,int gap) { for(int i=0;i<fans.length;i++) fan(when,i,type,Turn.TOGETHER,gap,70); }

    // ---- the parts. Each gets the moment of its first flower and returns its end. ----

    /** Three reports call everyone to their seats, then one bouquet over the whole width. */
    private int opening(int t) {
        for(int i=0;i<3;i++) open(t+i*36,0,THUNDER,Caliber.TEN,0);
        t+=190;
        int middle=fans.length/2;
        for(int i=0;i<fans.length;i++) fan(t-30+7*Math.abs(i-middle),i,Novelty.Type.STAR_BOUQUET,Turn.OUTWARD,35,80);
        // From the middle outwards on both sides
        var design=draw(crowd,CROWD);
        for(int i=0;i<=4;i++) for(int side=-1;side<=1;side+=2) if(i>0 || side>0) aim(t+i*12,side*i*34*room,design,Caliber.TEN);
        chord(t+110,3,draw(crowd,CROWD),Caliber.TWENTY);
        return t+200;
    }
    /** Large flowers and oddities in turn, each with the sky to itself. */
    private int interlude(int t) {
        for(int i=0;i<10;i++) {
            boolean special=i%2==1;
            var design=special?draw(odd,ODD):draw(grand,GRAND);
            var size=special?(r.nextBoolean()?Caliber.TWENTY:Caliber.THIRTY):i%4==0?Caliber.THIRTY:Caliber.FORTY;
            // The largest ones go up near the middle.
            open(t,mortar((r.nextDouble()*2-1)*(size==Caliber.FORTY?.3:.65)),design,size,0);
            t+=(SLOW.contains(design)?165:special?100:120)+r.nextInt(12);
        }
        return t;
    }
    /** Two designs and one sort of fan. It runs across the site, thickens, and ends in chords. Every round is a little denser than the one before. */
    private int swell(int t,int round,Novelty.Type ground) {
        Shell a=draw(crowd,CROWD),b=draw(crowd,CROWD);
        if(a==b) b=draw(crowd,CROWD);
        int last=fans.length-1;
        // There and back again
        for(int i=0;i<=last;i++) fan(t-20+i*70/last,i,ground,Turn.RIGHTWARD,35,80);
        for(int i=0;i<=last;i++) fan(t+130+i*70/last,last-i,ground,Turn.LEFTWARD,35,80);
        for(int i=0;i<9;i++) aim(t+i*13,(i-4)*34*room,a,Caliber.TEN);
        for(int i=0;i<9;i++) aim(t+138+i*13,(4-i)*34*room,b,Caliber.TEN);
        t+=275;
        int pairs=23+5*round;
        batteries(t,pairs,240./pairs,a,b);
        for(int i=0;i<=last;i++) fan(t+(i%2)*20,i,ground,Turn.TOGETHER,40,60);
        t+=275;
        wall(t,ground,45);
        chord(t,4,a,Caliber.TWENTY);
        chord(t+45,5+round,b,Caliber.TEN);
        chord(t+90,3+round%2,a,Caliber.TWENTY);
        if(round>0) chord(t+90,4+round,b,Caliber.SEVEN);
        return t+190;
    }
    /** Pairs of shells, mirrored about the middle, wandering over the batteries and in layers: small ones low, larger ones above them. */
    private void batteries(int t,int pairs,double gap,Shell a,Shell b) {
        for(int i=0;i<pairs;i++) {
            var size=LAYERS[i%LAYERS.length];
            // No two in a row open near each other.
            double share=(i*.618+.2)%1;
            int place=sides[Math.min(sides.length-1,(int)(share*sides.length))];
            int lean=(int)Math.round((12+share*(48+size.height*.85))*room)-place;
            var design=i/2%2==0?a:b;
            int when=t+(int)Math.round(i*gap);
            for(int side=-1;side<=1;side+=2) fires.add(new Fire(when-size.riseTicks,side*place,-4,design.ordinal()+32*size.ordinal(),r.nextLong(),side*lean,null));
        }
    }
    /** Beats that everything keeps to, a storm, a held breath, and then gold over the whole sky. */
    private int climax(int t) {
        var colours=new ArrayList<>(List.of(PEONY,CHANGING,DOUBLE_CORE,TRIPLE_CORE));
        Collections.shuffle(colours,r);
        // From both ends to the middle, one beat each, with the ground under them
        int beat=36;
        double[] places={1,.66,.33};
        for(int i=0;i<places.length;i++) {
            for(int side=-1;side<=1;side+=2) aim(t+i*beat,side*places[i]*170*room,colours.get(0),Caliber.TWENTY);
            int reach=(int)Math.round((1-places[i])*(fans.length/2));
            for(int stand:new int[]{reach,fans.length-1-reach}) fan(t+i*beat,stand,Novelty.Type.TIGER_TAIL,Turn.TOGETHER,beat,60);
        }
        t+=places.length*beat;
        wall(t,Novelty.Type.TIGER_TAIL,beat);
        open(t,0,QUAD_CORE,Caliber.FORTY,0);
        chord(t+beat,6,colours.get(1),Caliber.TEN);
        chord(t+2*beat,4,colours.get(0),Caliber.TWENTY);
        chord(t+3*beat,3,colours.get(1),Caliber.TWENTY);chord(t+3*beat,6,colours.get(0),Caliber.SEVEN);
        t+=4*beat+20;
        // The storm: faster and faster, first in two colours, then in two others
        batteries(t,22,8,colours.get(0),colours.get(1));
        for(int i=0;i<fans.length;i++) fan(t+(i%2)*15,i,Novelty.Type.STAR_BOUQUET,Turn.TOGETHER,30,70);
        for(int i=0;i<fans.length;i++) fan(t+130+(i%2)*15,i,Novelty.Type.CRACKLE_FLOWERS,Turn.TOGETHER,30,70);
        batteries(t+180,28,6,colours.get(2),colours.get(3));
        chord(t+355,4,SENRIN,Caliber.TWENTY);
        // Dark, and nearly quiet
        t+=355+150;
        wall(t-20,Novelty.Type.TIGER_TAIL,45);
        chord(t,4,NISHIKI,Caliber.TWENTY);
        chord(t+45,3,NISHIKI,Caliber.THIRTY);
        chord(t+90,5,NISHIKI,Caliber.TWENTY);
        // The last one: the largest weeping shells at once over smaller ones, with the whole row of fans below them and thunder at both ends
        t+=165;
        wall(t-10,Novelty.Type.TIGER_TAIL,25);
        for(int side=-1;side<=1;side++) aim(t,side*140*room,GOLDEN_WEEP,Caliber.FORTY);
        for(int side=-1;side<=1;side+=2) aim(t,side*70*room,GOLDEN_WEEP,Caliber.TWENTY);
        chord(t,6,NISHIKI,Caliber.TEN);
        for(int i=0;i<4;i++) for(int side=-1;side<=1;side+=2) aim(t+12+i*6,side*(150-i*40)*room,THUNDER,Caliber.TWENTY);
        return t+260;
    }
}
