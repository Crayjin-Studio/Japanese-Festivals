package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Novelty.Type.*;

/** Local, deterministic emitters. Time in seconds, distances in blocks. */
final class SparkShow {
    static final List<SparkShow> active=new ArrayList<>();
    static final int[] RAIN={0xff3344,0xffae39,0x66ff94,0x66beff,0xff70eb};
    private static final String[] FESTIVAL={
        "..###..#####.",".#..#......#.","#.##....#.#..",".##.#....#...","..##...#..#..",
        ".#..#####..#.","#...........#","..#########..","......#......",".##...#..##..",
        "#.....#....#.","....###.....#"};
    private static final String[] FISH={
        "......##.........",".....####........","...########....##",".###..#####...###",
        "####..######.###.","###############..",".###########.###.","...#######....###","......###......##"};
    /** Every ground piece of a finale burns at the same time, so the cap is a whole river bank. */
    static final int LIMIT=320;
    final Novelty.Type type;
    final long start,seed;
    final Vec3 origin,axis;
    final int duration;
    /** Fountains: height of the plume in blocks, and how far it leans along the row, in radians. */
    final double power,lean;
    private final double speed;
    /** Settings of the fan stand that fired this piece, or null. */
    final int[] aim;
    /** Set for the pieces that shoot. */
    final Volley volley;
    Vec3 mouse;
    double heading;

    SparkShow(Festivals.Shot shot,long start) {
        type=Novelty.Type.values()[-shot.kind()-1];
        this.start=start;
        seed=shot.seed();
        // A fan stand sends its own aim. Its tubes are part of the block.
        aim=shot.aim()!=null && type.fired()?shot.aim():null;
        axis=aim!=null?FanStand.right(aim):Vec3.atLowerCornerOf(Direction.from2DDataValue(shot.axis()&3).getClockWise().getNormal());
        heading=unit(19)*Math.TAU;
        boolean staged=shot.dz()>0;
        // The mouth of a tube standing on the ground, or of one set in a rack.
        origin=mouse=aim!=null?Vec3.atBottomCenterOf(shot.pos()):Vec3.atBottomCenterOf(shot.pos().above()).add(0,!staged && (plume() || type.fired())?.31:.08,0);
        power=aim!=null?FanStand.Dial.HEIGHT.of(aim):staged?shot.dz():type==JET?4.6:type==TIGER_TAIL?18:type==STAR_BOUQUET?13:type==CRACKLE_FLOWERS?11:7;
        // The upper bits of the axis tell how a fan opens. Full fans carry the length of the row's turn as "dx".
        var orders=Volley.Order.values();
        var order=staged?orders[Math.min((shot.axis()&255)>>2,orders.length-1)]:Volley.Order.SOLO;
        lean=!type.fired() || order.aimed()?Math.toRadians(shot.dx()):0;
        volley=aim!=null?new Volley(type,aim,origin,seed,shot.dx()):type.fired()?new Volley(type,order,origin,axis,power,lean,seed,shot.delay()/20.,order.aimed()?shot.delay()/20.:shot.dx()/20.):null;
        speed=muzzle(power);
        duration=volley!=null?volley.duration:type==MOUSE?95:plume()?staged?300:type==JET?160:235:235;
    }
    boolean plume() { return type==FOUNTAIN || type==JET; }
    static boolean valid(int kind) {
        int n=-kind-1;
        return n>=0 && n<Novelty.Type.values().length && !Novelty.Type.values()[n].handheld();
    }
    static void clear() { active.clear();Volley.silence();Sparkler.clear(); }
    static void start(Festivals.Shot shot) {
        if(!valid(shot.kind())) return;
        if(active.size()>=LIMIT) active.removeFirst();
        active.add(new SparkShow(shot,ticks+shot.delay()));
    }
    static boolean empty() { return active.isEmpty() && Sparkler.empty(); }
    static void tick() {
        Sparkler.tick();
        active.removeIf(s->ticks-s.start>=s.duration);
        int burning=0,index=0;
        for(var s:active) if(ticks>=s.start && s.volley==null) burning++;
        // A long row shares a few voices spread along it. Neighbours would only repeat the same hiss.
        int share=(burning+7)/8;
        for(var s:active) {
            int t=(int)(ticks-s.start);
            if(t<0) continue;
            if(s.volley!=null) { s.volley.tick(t);continue; }
            if(s.type==MOUSE) {
                s.heading+=.36*Math.sin(t*.4)+.19+(s.unit(t)-.5)*.32;
                Vec3 next=s.mouse.add(.24*Math.cos(s.heading),0,.24*Math.sin(s.heading));
                BlockPos p=BlockPos.containing(next);
                if(MC.level.hasChunkAt(p) && MC.level.isEmptyBlock(p) &&
                    MC.level.getBlockState(p.below()).isFaceSturdy(MC.level,p.below(),Direction.UP)) s.mouse=next;
                else s.heading+=Math.PI*.88;
            }
            if(s.plume() && t<s.duration-25 && (t+(int)(s.seed&7))%(5+burning/6)==0 && s.origin.distanceToSqr(MC.gameRenderer.getMainCamera().getPosition())<96*96) {
                Vec3 p=s.origin.add(s.along(s.power*.35*s.unit(t)));
                MC.level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,true,p.x,p.y,p.z,.012,.05,.004);
            }
            if(index++%share!=0 || t>=s.duration-20) continue;
            float tone=.92f+(float)s.unit(t)*.2f,gain=(float)Math.min(1.9,Math.sqrt(share));
            boolean tall=s.plume() && s.power>8;
            double reach=tall?34:16;
            if(tall) tone*=.86f;
            // Overlap long recordings instead of looping a short one.
            if(t%46==2) Reports.ground(Festivals.Cue.SIZZLE,s.mouse.add(0,s.type==NIAGARA?6:1,0),gain*(s.type==NIAGARA?.62f:s.type==MOUSE?.34f:.44f),tone*(s.type==NIAGARA?.84f:1.1f),reach);
            if(t%51==25) Reports.ground(Festivals.Cue.CRACKLE,s.mouse,gain*(s.type==NIAGARA?.3f:.2f),tone*1.15f,reach);
        }
        Volley.report();
    }
    private double unit(int i) {
        long x=seed+i*0x9e3779b97f4a7c15L;
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;
        x=(x^(x>>>27))*0x94d049bb133111ebL;
        return ((x^(x>>>31))>>>11)*0x1.0p-53;
    }
    private Vec3 plane(double x,double y) { return origin.add(axis.scale(x)).add(0,y,0); }
    private static void glow(Vec3 p,double size,int color,double power) {
        spark(p,size,color,power);
        spark(p,size*2.8,color,power*.21);
    }
    static void draw(float partial) {
        long began=System.nanoTime();
        int plumes=0,stars=0,crackle=0,flashes=0;
        for(var show:active) if(ticks>=show.start) {
            if(show.plume()) plumes++;
            if(show.volley!=null) {
                double t=(ticks-show.start+partial)/20.;
                stars+=show.volley.burning(t);
                crackle+=show.volley.crackling(t);
                flashes+=show.volley.flashing(t);
            }
        }
        Volley.loose=Math.clamp(1800./Math.max(1,stars),.25,1);
        Volley.flare=Math.clamp(90./Math.max(1,flashes),.12,1);
        Volley.keep=Math.clamp(8000./Math.max(1,crackle),.12,1);
        // One budget for the whole row: many plumes overlap on screen, so each needs fewer sparks.
        share=Math.clamp(20000./(PLUME*Math.max(1,plumes)),.12,1)*Math.sqrt(detail);
        double whole=detail;
        for(var show:active) {
            // Comets of a row share one budget too, together with the shells above. Far pieces cover few pixels.
            double far=Math.min(1,260/Math.sqrt(show.origin.distanceToSqr(eye)+1));
            detail=(show.volley==null?whole:whole*Math.clamp(170./Math.max(1,stars),.2,1))*far;
            show.render((ticks-show.start+partial)/20.);
        }
        detail=whole;
        Sparkler.draw(partial);
        cost=System.nanoTime()-began;
    }
    /** Time spent building the last frame, read by the development checks. */
    static long cost;
    private static final int PLUME=900;
    static double share=1;

    void render(double t) {
        double remaining=duration/20.-t;
        if(t<0 || remaining<=0) return;
        if(volley!=null) { volley.draw(t);return; }
        if(plume()) { plume(t,remaining);return; }
        if(type==PICTURE || type==LETTERS) {
            String[] rows=type==PICTURE?FISH:FESTIVAL;
            for(int y=0;y<rows.length;y++) for(int x=0;x<rows[y].length();x++) {
                if(rows[y].charAt(x)!='#' || t<x*.045) continue;
                Vec3 pos=plane((x-(rows[y].length()-1)*.5)*.59,2+(rows.length-y)*.59);
                int color=type==LETTERS?GOLD:y<4?0xff5129:WHITE;
                // Each lance is a small paper tube tied on by hand, burning almost white at its mouth.
                pos=pos.add(0,.07*(unit(x*17+y*3)-.5),0).add(axis.scale(.07*(unit(x*5+y*23)-.5)));
                double flame=(.78+.22*unit(31*x+y+(int)(t*22)))*Math.min(1,remaining*2);
                spark(pos,.3,color,flame);
                spark(pos,1.25,color,flame*.24);
                spark(pos,.15,WHITE,flame*.85);
                double f=(t*2+unit(x*79+y))%1;
                spark(pos.add(.17*f,-.69*f*f,0),.16,color,1-f);
            }
            return;
        }
        if(type==MOUSE) {
            glow(mouse,.26,RAIN[(int)(t*2)%5],Math.min(1,remaining*4));
            for(int i=0;i<42;i++) {
                double a=heading+2.3+1.7*unit(i),f=(t*4+unit(i+81))%1;
                spark(mouse.add(f*Math.cos(a),.16*Math.sin(f*Math.PI),f*Math.sin(a)),.09,GOLD,1-f);
            }
            return;
        }
        if(type==NIAGARA) { curtain(t,remaining);return; }
        int count=760;
        double lifetime=type==ARCH?1.55:.85;
        for(int i=0;i<count;i++) {
            double age=(t+lifetime*unit(i))%lifetime, born=t-age;
            if(born<0 || remaining+age<lifetime*.65) continue;
            int k=i*7+(int)Math.floor(born/lifetime+.00001)*257;
            double f=age/lifetime;
            Vec3 p=flight(i,k,age,born);
            if(p.y<origin.y) continue;
            // The eye joins about a thirtieth of a second of motion into a short streak.
            Vec3 before=flight(i,k,Math.max(0,age-.034),born);
            int color=type==WHEEL?(i%2==0?0xff6945:WHITE):unit(k)<.29?WHITE:GOLD;
            double alpha=(1-f*f)*Math.min(1,remaining*2),size=.05+.07*unit(k+3);
            stroke(before,p,size,Star.blend(color,0xffa04a,f*f*.6),alpha);
            if(i%3==0) spark(p,size*3.2,color,alpha*.2);
        }
        if(type==WHEEL) for(int i=0;i<4;i++) {
            double a=t*8+Math.sin(t)+i*Math.PI/2;
            glow(plane(2*Math.cos(a),6+2*Math.sin(a)),.3,i%2==0?0xffa080:WHITE,Math.min(1,remaining*2));
        }
    }

    // ---- fountains ----

    private static final double DRAG=1.3,PULL=9.8;
    /** Launch speed that carries a spark to the given height against drag. */
    private static double muzzle(double height) {
        double lo=0,hi=200,q=PULL/DRAG;
        for(int i=0;i<40;i++) {
            double v=(lo+hi)/2;
            if((v-q*Math.log(1+v/q))/DRAG<height) lo=v; else hi=v;
        }
        return lo;
    }
    /** Along the tube, "up" blocks from the mouth. */
    Vec3 along(double up) { return axis.scale(Math.sin(lean)*up).add(0,Math.cos(lean)*up,0); }
    // The jet builds up in about half a second, breathes while it burns and sinks at the end.
    private double pressure(double t) {
        return Math.min(1,.38+t*1.5)*Math.clamp(.3+(duration/20.-t)*.55,0,1)*(1+.05*Math.sin(t*6.3+seed%7)+.035*Math.sin(t*15.1+seed%5));
    }
    private int tint(double t) {
        if(type==FOUNTAIN) return GOLD;
        double f=t*.55;
        int n=(int)f;
        return Star.blend(RAIN[n%5],RAIN[(n+1)%5],(f-n-.8)*5);
    }
    private Vec3 flight(Vec3 v,double age,double wind) {
        double run=-Math.expm1(-DRAG*age)/DRAG;
        return origin.add(v.x*run+wind*age*age,v.y*run-PULL/DRAG*(age-run),v.z*run+.3*wind*age*age);
    }
    /** A jet of burning metal. It leaves the tube as one white column, slows in the air, spreads and rains back. */
    private void plume(double t,double remaining) {
        double end=Math.min(1,remaining*1.6),force=pressure(t),wind=.35+.25*Math.sin(t*.7+origin.x*.03);
        double apex=Math.log(1+speed*DRAG/PULL)/DRAG,life=apex*1.5,cone=type==JET?.095:.135;
        double wide=Math.pow(power/7,.62);
        boolean tall=power>8;
        int now=tint(t);
        Vec3 up=along(1);
        // Near the mouth the grains are too dense to tell apart: one soft shaft that dissolves into them.
        Vec3 q=origin;
        double before=1;
        int tone=WHITE;
        for(int i=1;i<=10;i++) {
            double age=apex*.42*i/10,back=t-age,f=i/10.;
            if(back<0) break;
            Vec3 p=flight(up.scale(speed*.82*pressure(back)),age,wind);
            double glow=Math.pow(1-f,1.6)*(.8+.2*unit((int)(back*45)));
            int c=Star.blend(WHITE,now,f*1.4);
            ribbon(p,q,(.10+.55*f)*wide,c,glow*end*.8,tone,before*end*.8);
            spark(p,(.5+1.3*f)*wide,now,glow*end*.13);
            q=p;before=glow;tone=c;
        }
        int count=(int)(PLUME*share);
        double grain=Math.pow(share,-.28);
        for(int i=0;i<count;i++) {
            double clock=t/life+unit(i);
            int turn=(int)Math.floor(clock),k=i*7+turn*7919+4000;
            double age=(clock-turn)*life,born=t-age,burn=life*(.35+.65*Math.sqrt(unit(k)));
            if(born<0 || age>burn) continue;
            double a=unit(k+2)*Math.TAU,w=unit(k+3),out=cone*(.35+2.1*w*w),v=speed*pressure(born)*(.5+.5*Math.sqrt(unit(k+1)));
            double along=v*out*Math.cos(a),aside=v*out*Math.sin(a);
            Vec3 way=new Vec3(v*up.x+axis.x*along-axis.z*aside,v*up.y,v*up.z+axis.z*along+axis.x*aside);
            Vec3 p=flight(way,age,wind);
            if(p.y<origin.y-.1) continue;
            // Step back along the present velocity for the short streak that the eye sees.
            double slow=Math.exp(-DRAG*age),blur=Math.min(age,tall?.075:.045);
            Vec3 past=p.subtract(blur*(way.x*slow+2*wind*age),blur*(way.y*slow-PULL/DRAG*(1-slow)),blur*(way.z*slow+.6*wind*age));
            double f=age/burn,alpha=(1-f*f*f)*end*(.6+.4*unit(k+(int)(t*24)));
            int color=type==JET?tint(born):unit(k+4)<.4?WHITE:GOLD;
            double size=(tall?.055:.035)*(1+1.3*unit(k+5))*wide*grain;
            stroke(past,p,size,Star.blend(color,0xff8a34,f*f*(type==JET?.35:.85)),alpha);
            if(i%4==0) spark(p,size*4.5,color,alpha*.2);
            // Coarse grains crackle as they go out.
            if(i%9==0 && f>.86) for(int n=0;n<3;n++)
                spark(p.add((unit(k+n*3+10)-.5)*.9*wide,(unit(k+n*3+11)-.5)*.9*wide,(unit(k+n*3+12)-.5)*.9*wide),size*1.3,0xffeecb,end*.9*unit(k+n+(int)(t*30)));
        }
        double flicker=(.85+.15*unit((int)(t*25)))*end*Math.min(1,force);
        spark(origin,.2*wide,WHITE,flicker);
        spark(origin.add(up.scale(.3*wide)),.75*wide,type==JET?now:0xffd694,.6*flicker);
        spark(origin.add(up.scale(power*.22)),power*.34,type==JET?now:0xffb560,(tall?.17:.075)*flicker);
        spark(origin.add(0,.1,0),power*.26,type==JET?now:0xffa850,(tall?.15:.09)*flicker);
    }

    private Vec3 flight(int i,int k,double age,double born) {
        double u=unit(k),v=unit(k+1),w=unit(k+2),x,y,z=(w-.5)*age;
        switch(type) {
            case WHEEL -> {
                double a=born*8+Math.sin(born)+(i%4)*Math.PI/2,r=2+age*v;
                x=r*Math.cos(a)-age*(4+u*3)*Math.sin(a);
                y=6+r*Math.sin(a)+age*(4+u*3)*Math.cos(a)-4.9*age*age;
            }
            case ARCH -> {
                x=(i%2==0?-1:1)*(6-age*(7.6+.55*u));
                y=age*(7.46+.6*v-4.9*age);
            }
            default -> { return origin; }
        }
        return plane(x,y).add(-axis.z*z,0,axis.x*z);
    }

    /**
     * Niagara: aluminium lances hang side by side from a sagging wire and light one after another.
     * Near the wire their showers merge into one sheet. Lower down it parts into streaks that fall at a steady speed.
     */
    private void curtain(double t,double remaining) {
        final int lances=57;
        for(int n=0;n<lances;n++) {
            double x=(n-(lances-1)*.5)*.5,lit=t-(x+14)*.035;
            if(lit<0) continue;
            double strength=Math.min(1,lit*2.5)*Math.clamp((remaining-1.2*unit(n+900))*1.4,0,1)*(.7+.3*unit(n*31+(int)(t*24)));
            if(strength<=0) continue;
            double top=12-.85*(1-x*x/196)-.05*unit(n+700);
            Vec3 mouth=plane(x,top);
            spark(mouth,.3,WHITE,strength);
            spark(mouth,1.3,0xffdca0,.42*strength);
            for(int h=0;h<2;h++) {
                double side=x+(h-.5)*.25+.06*Math.sin(t*3.1+n*1.7+h*2),reach=Math.min(1,lit/1.5);
                double sway=gust(t,x);
                Vec3 a=plane(side,top),b=plane(side+.5*sway,top-3.1*reach),c=plane(side+1.9*sway,top-7.2*reach),d=plane(side+3.6*sway,top-11*reach);
                double pulse=.75+.25*Math.sin(t*9.3+n*2.39+h);
                ribbon(a,b,.62,0xfff0d2,.50*strength,0xffdda4,.27*strength*pulse);
                ribbon(b,c,.72,0xffdda4,.27*strength*pulse,0xffbd70,.10*strength);
                ribbon(c,d,.80,0xffbd70,.10*strength,0xffa050,.015*strength);
            }
            for(int i=0;i<92;i++) {
                int id=n*96+i;
                double period=2.35,phase=(t+period*unit(id))%period,born=t-phase;
                if(born<(x+14)*.035 || remaining+phase<.35) continue;
                int k=id*5+(int)Math.floor(born/period+.00001)*7919+6000;
                double burn=period*(.45+.55*Math.sqrt(unit(k)));
                if(phase>burn) continue;
                Vec3 p=fall(x,top,k,phase,t);
                double f=phase/burn,power=strength*(1-f*f*f);
                if(p.y<origin.y+.05) {
                    // Sparks scatter briefly on the ground instead of vanishing in the air.
                    if(i%4==0) spark(new Vec3(p.x,origin.y+.06,p.z),.16+.2*unit(k+6),GOLD,power*.5);
                    continue;
                }
                stroke(fall(x,top,k,Math.max(0,phase-.05-.07*unit(k+7)),t),p,.045+.035*unit(k+3),f<.35?0xfff2da:Star.blend(0xffe0a4,0xff9a45,f),power);
            }
            if(n%4==0) {
                spark(plane(x,.1),1.6,0xffb45e,.12*strength);
                spark(plane(x,8.6),3.3,0xffcf92,.055*strength);
            }
        }
    }
    private double gust(double t,double x) { return .16*Math.sin(t*.9+x*.22)+.1*Math.sin(t*1.9+x*.51+unit(3)*6); }
    private Vec3 fall(double x,double top,int k,double age,double t) {
        // Light sparks reach terminal speed within half a second.
        double settle=.45*(1-Math.exp(-age/.45)),speed=6.6+1.8*unit(k+1);
        double y=top-speed*(age-settle)-(1+1.6*unit(k+2))*settle;
        double out=(unit(k+4)-.5)*1.5*settle+gust(t-age*.5,x)*age*age*.75+(unit(k+5)-.5)*.35*age;
        double deep=(unit(k+6)-.5)*(1.1*settle+.25*age);
        return plane(x+out,y).add(-axis.z*deep,0,axis.x*deep);
    }
}
