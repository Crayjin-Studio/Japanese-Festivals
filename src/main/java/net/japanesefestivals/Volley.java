package net.japanesefestivals;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.japanesefestivals.FanStand.Dial;
import net.japanesefestivals.Festivals.Cue;
import net.japanesefestivals.Novelty.Type;
import static net.japanesefestivals.Sky.*;

/**
 * Fired ground pieces: a station of tubes set like the ribs of a fan. Each tube shoots a thick-tailed comet,
 * a handful of loose stars or a small crackling shell. The whole program is fixed when the fuse is lit.
 */
final class Volley {
    /** How the tubes of one station follow each other. Sent as part of a shot, so append only. */
    enum Order {
        TOGETHER, RIGHTWARD, LEFTWARD, WAVE, SINGLE, NARROW, SOLO;
        /** These two are aimed by the rack. The others are full fans. */
        boolean aimed() { return this==SINGLE || this==NARROW; }
    }
    /** Seconds that a row keeps firing before its closing fan. */
    static final double SHOW=15;
    private static final int[][] FLOWERS={{0xff3f86,0xffdf9a},{0xff3038,0xffc56a},{0x5a86ff,0xdfe6ff},{0xff48b4,0xff3a4c},{0xffd98c,0x58f08c}};

    private record Cast(double at,double over,Vec3 from,int color,double flash,List<Star> stars) {}
    /** Crackling granules glow faintly while they fly, then burst one by one. */
    private record Grain(Vec3 v,double pop,int color,int salt) {}
    private record Crackle(double at,double over,Vec3 from,double snap,double size,List<Grain> grains) {}
    private record Sound(int tick,Cue cue,Vec3 at,float gain,float pitch,double reach) {}

    private final Type type;
    private final Order order;
    private final Vec3 mouth,axis,deep,up;
    private final double power,lean;
    /** Flight speed. Faster stars cover the same way in less time. */
    private final double haste;
    private final Random r;
    private final List<Cast> casts=new ArrayList<>();
    private final List<Crackle> crackles=new ArrayList<>();
    private final List<Sky.Bloom.Floret> florets=new ArrayList<>();
    private final List<Sound> sounds=new ArrayList<>();
    private final TreeMap<Integer,Integer> salvos=new TreeMap<>();
    final int duration;

    /** "Phase" is how long this station waits for its turn in the row, "span" how long the last one waits. */
    Volley(Type type,Order order,Vec3 mouth,Vec3 axis,double power,double lean,long seed,double phase,double span) {
        this.type=type;this.order=order;this.mouth=mouth;this.axis=axis;this.power=power;this.lean=lean;
        deep=new Vec3(-axis.z,0,axis.x);
        up=new Vec3(0,1,0);
        haste=1;
        r=new Random(seed);
        double close;
        if(order==Order.SOLO) {
            // A single piece shows everything it can: from the left, from the right, all at once, then the finish.
            double[] when={.1,2.0,3.9,5.7,7.1,8.7};
            int[] way={1,-1,0,1,-1,0};
            for(int i=0;i<when.length;i++) salvo(when[i],i,way[i]);
            close=9.15;
        } else {
            double base=type==Type.TIGER_TAIL?1.9:type==Type.STAR_BOUQUET?1.7:2.1;
            // A wave must reach the far end before it can come back.
            double period=order==Order.WAVE?Math.max(base,span+1.3):base;
            int round=0;
            for(double at=0;at<SHOW-1;at+=period,round++) switch(order) {
                case RIGHTWARD -> salvo(at,round,1);
                case LEFTWARD -> salvo(at,round,-1);
                case WAVE -> salvo(round%2==0?at:at+span-2*phase,round,round%2==0?1:-1);
                default -> salvo(at,round,0);
            }
            // However the row was lit, the closing fans leave together.
            close=SHOW+span-phase;
            salvo(close,0,0);
            close+=.45;
        }
        salvo(close,1,0);
        duration=(int)Math.ceil((close+3.6)*20);
        sounds.sort(Comparator.comparingInt(Sound::tick));
    }

    /** One piece on a fan stand: a few salvos with the stand's own aim, order and pace. */
    Volley(Type type,int[] dials,Vec3 floor,long seed,int first) {
        this.type=type;order=Order.SOLO;lean=0;
        axis=FanStand.right(dials);
        up=FanStand.up(dials);
        deep=axis.cross(up);
        mouth=floor.add(0,.7,0);
        power=Dial.HEIGHT.of(dials);
        haste=Dial.SPEED.of(dials)/100.;
        r=new Random(seed);
        int n=Dial.TUBES.of(dials);
        var turn=FanStand.Turn.values()[Dial.TURN.of(dials)];
        double end=0;
        for(int i=0;i<FanStand.ROUNDS;i++) {
            double at=i*Dial.GAP.of(dials)/20.;
            for(int tube=0;tube<n;tube++) {
                double wait=turn.place(tube,n,first+i,seed)*Dial.PACE.of(dials)/20.;
                tube(at+wait+.012*r.nextDouble(),FanStand.angle(dials,tube)+Math.toRadians(r.nextGaussian()*.7),floor.add(FanStand.mouth(dials,tube)),first+i);
            }
            salvos.put((int)Math.round(at*20),color(first+i));
        }
        for(var c:casts) end=Math.max(end,c.at+c.over);
        for(var c:crackles) end=Math.max(end,c.at+c.over);
        for(var f:florets) end=Math.max(end,f.delay()+2);
        duration=(int)Math.ceil(end*20)+4;
        sounds.sort(Comparator.comparingInt(Sound::tick));
    }

    private void salvo(double at,int round,int way) {
        int tubes=order==Order.SINGLE?1:order==Order.NARROW?3:type==Type.TIGER_TAIL?7:5;
        double half=order==Order.NARROW?9:type==Type.TIGER_TAIL?46:41,gap=type==Type.TIGER_TAIL?.11:.16;
        for(int i=0;i<tubes;i++) {
            int rib=way<0?tubes-1-i:i;
            double side=tubes==1?0:2.*rib/(tubes-1)-1;
            double when=at+(way==0?.018*r.nextDouble():i*gap);
            // Tubes are nailed to a frame by hand and never sit at perfect angles.
            tube(when,lean+Math.toRadians(side*half+r.nextGaussian()*1.1),mouth.add(axis.scale(side*(tubes==1?0:.42))),round);
        }
        salvos.put((int)Math.round(at*20),color(round));
    }
    private int color(int round) {
        return switch(type) {
            case TIGER_TAIL -> round%3==1?0xffa552:0xffe2c4;
            case STAR_BOUQUET -> FLOWERS[round%5][0];
            default -> round%2==0?0xff6a4c:0xffd9a0;
        };
    }
    private Vec3 aim(double angle,double loose) {
        double a=angle+r.nextGaussian()*loose,d=r.nextGaussian()*(loose+.025);
        return axis.scale(Math.sin(a)*Math.cos(d)).add(deep.scale(Math.sin(d))).add(up.scale(Math.cos(a)*Math.cos(d)));
    }
    private void sound(double at,Cue cue,Vec3 where,double gain,double pitch,double reach) {
        sounds.add(new Sound((int)Math.round(at*20),cue,where,(float)gain,(float)(pitch*(.93+.14*r.nextDouble())),reach));
    }
    private void cast(double at,Vec3 from,int color,double flash,List<Star> stars) {
        double over=.6;
        for(var s:stars) over=Math.max(over,s.expires());
        casts.add(new Cast(at,over,from,color,flash,stars));
    }

    private void tube(double at,double angle,Vec3 from,int round) {
        double k=power/30;
        switch(type) {
            case TIGER_TAIL -> {
                // Pressed charcoal comets: a thick pillar of fire from the mouth. Titanium rounds burn white,
                // plain charcoal rounds burn amber, live longer and bend over.
                boolean amber=round%3==1;
                double life=(amber?2.05:1.6)*(1+.05*r.nextGaussian())/haste;
                double reach=power*(1+.04*r.nextGaussian()),snap=(amber?1.7:1.35)*haste;
                Vec3 way=aim(angle,.006);
                var stars=new ArrayList<Star>();
                // Crumbs break off the comet and follow close behind, which makes the tail a brush stroke, not a line.
                for(int i=0;i<4;i++) {
                    Vec3 d=i==0?way:way.add(r.nextGaussian()*.011,r.nextGaussian()*.011,r.nextGaussian()*.011);
                    stars.add(new Star(d.scale(Star.muzzle(reach*(1-.055*i),snap,life)),life*(1-.05*i),amber?0xffc983:0xfff4e4,r.nextInt())
                        .snap(snap).size((i==0?.95:.5)*Math.sqrt(k)).sink((amber?5.2:3)*Math.sqrt(k)).drift(-.6).wane(.25)
                        .tail((amber?1.5:1.2)*(1-.1*i)/haste,amber?0xffa04a:0xffd6ae,(i==0?4.4:4.8)*Math.sqrt(k)).bend(.12).scatter((i==0?.34:.72)*Math.sqrt(k)));
                    if(i>0) stars.get(i).glow=.28;
                }
                cast(at,from,amber?0xffa552:0xffd9b0,.75,stars);
                sound(at,Cue.LAUNCH,from,.62,1.35,60);
            }
            case STAR_BOUQUET -> {
                int[] pair=FLOWERS[round%5];
                var stars=new ArrayList<Star>();
                for(int i=0;i<10;i++) {
                    double life=1.75*(1+.09*r.nextGaussian())/haste,reach=power*(.62+.4*Math.sqrt(r.nextDouble()));
                    stars.add(new Star(aim(angle,.13).scale(Star.muzzle(reach,3.1*haste,life)),life,pair[i%3==0?1:0],r.nextInt()).snap(3.1*haste)
                        .size((.72+.3*r.nextDouble())*Math.sqrt(k*1.4)).sink(3.4).drift(r.nextGaussian()*.4).tail(.3/haste,Star.CHARCOAL,.55).wane(.12)
                        .bend(.6).scatter(.55).end(i%4==1?Star.End.BLINK:Star.End.PLAIN));
                }
                cast(at,from,Star.blend(pair[0],GOLD,.5),.7,stars);
                sound(at,Cue.LAUNCH,from,.7,1.12,60);
            }
            default -> {
                if(round%2==0) {
                    // Small shells: a thin rising line, then a coarse red and white flower full of crackle.
                    double life=(.72+.1*r.nextDouble())/haste;
                    var climb=new Star(aim(angle,.05).scale(Star.muzzle(power*(.82+.3*r.nextDouble()),2.4*haste,life)),life,Star.CHARCOAL,r.nextInt())
                        .snap(2.4*haste).size(.55).sink(3).tail(.45/haste,0xffa860,.7).bend(.5).scatter(.5);
                    climb.glow=.45;
                    cast(at,from,0xffb070,.8,List.of(climb));
                    sound(at,Cue.LAUNCH,from,.5,1.5,45);
                    Vec3 centre=climb.at(from,life);
                    var petals=new ArrayList<Star>();
                    boolean red=r.nextInt(3)!=0;
                    double turn=r.nextDouble()*Math.TAU,wide=6.4*Math.sqrt(k*1.6);
                    for(int i=0;i<13;i++) {
                        double burn=.8*(1+.12*r.nextGaussian());
                        petals.add(new Star(Bloom.direction(i,13,turn+i*2.399963).scale(Star.muzzle(wide*(.7+.45*r.nextDouble()),4.6,burn)),burn,
                            red && i%2==0?0xff4a40:0xffeed8,r.nextInt()).snap(4.6).size(.75).sink(2.4)
                            .tail(.36,red?0xff8a62:0xffd3a0,2.8).bend(.8).scatter(.42).end(Star.End.CRACKLE));
                        petals.getLast().glow=.6;
                    }
                    florets.add(new Bloom.Floret(centre,at+life,red?0xff8060:0xffd9a8,1.0,petals));
                    crackle(at+life+.12,centre,null,52,wide*1.15,.12,1.75,red);
                    sound(at+life,Cue.POP,centre,.6,1.2,70);
                    sound(at+life+.15,Cue.CRACKLE,centre,1,1.1,70);
                } else {
                    // Mines: the granules fly straight out of the tube and burst all the way up.
                    crackle(at,from,aim(angle,.02),110,power*1.05,.25/haste,2.1/haste,round%4==1);
                    cast(at,from,0xffc080,1.2,List.of());
                    sound(at,Cue.LAUNCH,from,.6,1.2,50);
                    sound(at+.35,Cue.CRACKLE,from.add(up.scale(power*.4)),1,1,70);
                }
            }
        }
    }
    private void crackle(double at,Vec3 from,Vec3 way,int count,double reach,double first,double last,boolean red) {
        var grains=new ArrayList<Grain>();
        double snap=way==null?4.4:2.2*haste;
        for(int i=0;i<count;i++) {
            Vec3 d=way==null?Bloom.direction(r.nextInt(64),64,r.nextDouble()*Math.TAU)
                :way.add(r.nextGaussian()*.17,r.nextGaussian()*.09,r.nextGaussian()*.17).normalize();
            double far=reach*(way==null?.25+.75*Math.sqrt(r.nextDouble()):.22+.78*r.nextDouble());
            // Most of them burst in one thick patter, a few come late.
            double pop=first+(last-first)*Math.pow(r.nextDouble(),1.35);
            grains.add(new Grain(d.scale(Star.muzzle(far,snap,way==null?1.4:1.4/haste)),pop,red && r.nextInt(3)==0?0xff7a6a:r.nextInt(5)==0?0xffc98a:0xfff3df,r.nextInt()));
        }
        crackles.add(new Crackle(at,last+.2,from,snap,Math.sqrt(power/18),grains));
    }

    // ---- playing ----

    private static final List<Sound> due=new ArrayList<>();
    void tick(int t) {
        int cue=t+Reports.LEAD;
        for(var s:sounds) {
            // The first shots go off before a voice could be prepared for them.
            if(s.tick==cue || t==0 && s.tick<cue) due.add(s);
            else if(s.tick>cue) break;
        }
        if(salvos.containsKey(t)) {
            // About three clouds per salvo, from anywhere along the row.
            long stations=SparkShow.active.stream().filter(v->v.volley!=null && ticks>=v.start).count();
            if(r.nextDouble()*stations<3) Smoke.bank(mouth,power);
            for(int i=0;i<3;i++) MC.level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,true,
                mouth.x+r.nextGaussian()*.3,mouth.y,mouth.z+r.nextGaussian()*.3,r.nextGaussian()*.012,.03+.03*r.nextDouble(),r.nextGaussian()*.012);
        }
    }
    /** A long row fires dozens of tubes at once. A few voices, spread along it, stand for all of them. */
    static void report() {
        if(due.isEmpty()) return;
        for(var cue:List.of(Cue.LAUNCH,Cue.POP,Cue.CRACKLE)) {
            int beat=cue==Cue.CRACKLE?3:2,most=cue==Cue.CRACKLE?2:3;
            if(ticks%beat!=0) continue;
            var same=due.stream().filter(s->s.cue==cue).toList();
            due.removeAll(same);
            int n=Math.min(most,same.size());
            if(n==0 || Reports.crowded()) continue;
            float gain=(float)Math.min(1.8,Math.sqrt((double)same.size()/n));
            for(int i=0;i<n;i++) {
                var s=same.get((int)((i+.5)*same.size()/n));
                Reports.ground(cue,s.at,s.gain*gain,s.pitch,s.reach);
            }
        }
    }
    static void silence() { due.clear(); }

    /** Share of the crackle to draw. In a very long row the flowers cover each other, so some can be left out. */
    static double keep=1;
    /** Share of the loose stars to draw, and strength of the muzzle flashes. Many side by side would merge into a white bar. */
    static double loose=1,flare=1;
    int flashing(double t) {
        int n=0;
        for(var c:casts) if(t>=c.at && t<c.at+.4) n++;
        return n;
    }
    int crackling(double t) {
        int n=0;
        for(var f:florets) if(t>=f.delay() && t<f.delay()+1.2) n+=f.petals().size()*3;
        for(var c:crackles) if(t>=c.at && t<c.at+c.over) n+=c.grains.size();
        return n;
    }
    int burning(double t) {
        int n=0;
        for(var c:casts) if(t>=c.at && t<c.at+c.over) n+=c.stars.size();
        for(var f:florets) if(t>=f.delay() && t<f.delay()+1.2) n+=f.petals().size();
        return n;
    }
    /** Colour and strength of the light that the latest salvo throws on the smoke. */
    Map.Entry<Integer,Double> glare(double t) {
        var last=salvos.floorEntry((int)(t*20));
        if(last==null) return null;
        double age=t-last.getKey()/20.;
        return Map.entry(last.getValue(),.62*Math.min(1,age*8)*Math.exp(-1.1*age));
    }
    Vec3 middle() { return mouth.add(up.scale(power*.38)); }

    void draw(double t) {
        for(var c:casts) {
            double age=t-c.at;
            if(age<0 || age>c.over) continue;
            int star=0;
            for(var s:c.stars) if(c.stars.size()<8 || net.minecraft.util.Mth.frac(star++*.618+c.at*7+c.from.x*.37+c.from.z*.37)<loose) s.draw(brush,c.from,age);
            if(age<.4) {
                double k=Math.sqrt(power/20)*c.flash;
                spark(c.from.add(0,.3,0),.8*k,WHITE,flare*Math.exp(-16*age));
                spark(c.from.add(0,.7*k,0),3.4*k,c.color,.45*flare*Math.exp(-11*age));
                spark(c.from.add(0,k,0),10*k,c.color,.13*flare*Math.exp(-8*age));
            }
        }
        int order=0;
        for(var f:florets) if(order++*.618%1<keep && t>=f.delay() && t<f.delay()+2) f.draw(brush,t);
        for(var c:crackles) {
            double age=t-c.at;
            if(age>=0 && age<c.over) draw(c,age);
        }
    }
    private static void draw(Crackle c,double age) {
        double run=Math.log1p(c.snap*age)/c.snap,fall=2.6*(age+Math.expm1(-age));
        int order=0;
        for(var g:c.grains) {
            if(order++*.618%1>=keep) continue;
            double after=age-g.pop;
            if(after>.13) continue;
            if(after<0) {
                Vec3 p=c.from.add(g.v.x*run+.5*age*age,g.v.y*run-fall,g.v.z*run);
                spark(p,.1*c.size,0xff8a3c,.3+.3*unit(g.salt,(int)(age*24)));
                continue;
            }
            double stop=Math.log1p(c.snap*g.pop)/c.snap;
            Vec3 p=c.from.add(g.v.x*stop+.5*g.pop*g.pop,g.v.y*stop-2.6*(g.pop+Math.expm1(-g.pop)),g.v.z*stop);
            double f=after/.13,lit=Math.pow(1-f,1.3),far=(.35+1.15*Math.sqrt(f))*c.size*(.6+.7*unit(g.salt,1));
            spark(p,.42*c.size,WHITE,lit);
            spark(p,2.2*c.size,g.color,lit*.3);
            int rays=detail<.6?3:5;
            for(int i=0;i<rays;i++) {
                double y=2*unit(g.salt,i*2+2)-1,a=unit(g.salt,i*2+3)*Math.TAU,out=Math.sqrt(1-y*y);
                Vec3 d=new Vec3(Math.cos(a)*out,y,Math.sin(a)*out);
                stroke(p.add(d.scale(far*.35)),p.add(d.scale(far)),.075*c.size,g.color,lit*.95);
            }
        }
    }
    private static double unit(int salt,int i) {
        int x=salt+i*0x9e3779b9;
        x=(x^(x>>>16))*0x7feb352d;
        x=(x^(x>>>15))*0x846ca68b;
        return ((x^(x>>>16))>>>8)*0x1.0p-24;
    }
    /** Directions of the tubes, for the frame that stands on the ground. */
    double[] ribs() {
        int n=order==Order.SINGLE?1:order==Order.NARROW?3:type==Type.TIGER_TAIL?7:5;
        double half=order==Order.NARROW?9:type==Type.TIGER_TAIL?46:41;
        var out=new double[n];
        for(int i=0;i<n;i++) out[i]=lean+(n==1?0:Math.toRadians(half*(2.*i/(n-1)-1)));
        return out;
    }
}
