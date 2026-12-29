package net.japanesefestivals;

import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;
import static net.japanesefestivals.Novelty.Type.*;

/**
 * Fireworks held in the hand. The stick is a solid object (drawn by {@link BenchScene}) that burns away from the tip,
 * so the fire creeps towards the fingers. Everything is a function of the time since lighting.
 */
final class Sparkler {
    /** Seconds until the last spark of a senko-hanabi, and until its ball lets go of the paper. */
    static final double QUIET=23.1,FALL=23.9;
    private record Held(Vec3 ball,double age,boolean dropped,int paper) {}
    private static final Map<Integer,Held> held=new HashMap<>();
    private static final List<Ember> embers=new ArrayList<>();

    /** The molten ball after it has left the stick. */
    private record Ember(Vec3 from,double drop,long start,double heat,int seed) {
        void draw(double t) {
            double fall=Math.sqrt(drop/4.9);
            if(t<fall) {
                double y=4.9*t*t,before=4.9*Math.max(0,t-.03)*Math.max(0,t-.03);
                Vec3 p=from.add(0,-y,0);
                stroke(from.add(0,-before,0),p,.017,0xff8a3c,heat);
                spark(p,.055,0xff6326,.5*heat);
                return;
            }
            // It breaks up on the ground, and each bead cools through red to black.
            double age=t-fall;
            for(int i=0;i<9;i++) {
                double life=.35+.95*hash(seed,i*5),run=-Math.expm1(-9*age)*(.03+.15*hash(seed,i*5+1)),a=hash(seed,i*5+2)*Math.TAU;
                if(age>life) continue;
                double hop=Math.max(0,.55*hash(seed,i*5+3)*age-4.9*age*age),f=age/life;
                Vec3 p=from.add(Math.cos(a)*run,.012-drop+hop,Math.sin(a)*run);
                spark(p,.012+.008*hash(seed,i*5+4),Star.blend(0xffa04c,0x8c1c06,f*1.3),(1-f*f)*heat);
                spark(p,.05,0xff5a20,.25*(1-f)*(1-f)*heat);
            }
        }
    }

    static void clear() { held.clear();embers.clear(); }
    static boolean empty() {
        if(!embers.isEmpty()) return false;
        for(var p:MC.level.players()) if(lit(p)!=null) return false;
        return true;
    }
    static Novelty.Type lit(Player p) {
        return p.isUsingItem() && p.getUseItem().getItem() instanceof Novelty item && item.type.handheld()?item.type:null;
    }
    /** Each bundle holds papers of several colours. */
    static int paper(Player p) { var h=held.get(p.getId());return h==null?0:h.paper; }
    static boolean main(Player p) { return p.getUsedItemHand()==InteractionHand.MAIN_HAND; }
    static double age(Player p,float partial) { return (p.getTicksUsingItem()+partial)/20.; }

    static void tick() {
        embers.removeIf(e->ticks-e.start>50);
        var seen=new HashSet<Integer>();
        for(var p:MC.level.players()) {
            var type=lit(p);
            if(type==null) continue;
            // Standing still, the body lags up to 50 degrees behind the view, and the arm would miss the stick.
            p.yBodyRot+=.45f*Mth.wrapDegrees(p.getYHeadRot()-p.yBodyRot);
            double age=age(p,1);
            Vec3 tip=point(p,main(p),type,front(type,age),1);
            if(type==SENKO) {
                seen.add(p.getId());
                var last=held.get(p.getId());
                boolean dropped=last!=null && last.dropped && last.age<age;
                if(!dropped && age>=FALL) {
                    release(tip,.8);
                    dropped=true;
                }
                held.put(p.getId(),new Held(tip,age,dropped,last!=null && last.age<age?last.paper:MC.level.random.nextInt(64)));
            }
        }
        // Shaken off, or let go early: the ball falls from where it last was.
        held.entrySet().removeIf(entry->{
            if(seen.contains(entry.getKey())) return false;
            var last=entry.getValue();
            if(!last.dropped && last.age>.6) release(last.ball,1);
            return true;
        });
    }
    /** A thread of smoke from the scorched end. It rises straight, then starts to waver. */
    private static void wisp(Vec3 from,double t,double strength) {
        Vec3 q=from;
        for(int i=1;i<=14;i++) {
            double f=i/14.,y=.42*f;
            Vec3 p=from.add(.05*f*f*Math.sin(t*2.3-f*7),y,.05*f*f*Math.cos(t*1.9-f*6));
            ribbon(q,p,.003+.012*f,0x8d8f96,strength*Math.sin(Math.PI*(f-1/14.)),0x8d8f96,strength*Math.sin(Math.PI*f));
            q=p;
        }
    }
    private static void release(Vec3 from,double heat) {
        if(MC.player==null) return;
        var hit=MC.level.clip(new ClipContext(from,from.add(0,-5,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,MC.player));
        embers.add(new Ember(from.add(0,-.014,0),Math.max(.02,from.y-hit.getLocation().y),ticks,heat,(int)ticks*31+embers.size()));
    }

    // ---- the stick ----

    /** Position of the burning end along the stick: 1 when new, 0 at the fingers. */
    static double front(Novelty.Type type,double age) {
        return type==SENKO?1-.66*Math.clamp(age/QUIET,0,1):1-.55*Math.clamp((age-.2)/9.1,0,1);
    }
    private static Vec3 reach(Player p,boolean main,float partial,double reach,double offset,double down) {
        Vec3 front=p.getViewVector(partial);
        double side=(p.getMainArm()==HumanoidArm.RIGHT)==main?1:-1;
        Vec3 horizontal=Vec3.directionFromRotation(0,p.getViewYRot(partial)+90);
        Vec3 vertical=horizontal.cross(front);
        return p.getEyePosition(partial).add(front.scale(reach)).add(horizontal.scale(offset*side)).add(vertical.scale(-down));
    }
    static Vec3 grip(Player p,boolean main,float partial) { return reach(p,main,partial,.46,.355,.165); }
    static Vec3 elbow(Player p,boolean main,float partial) { return reach(p,main,partial,.22,.62,.62); }

    /** A point on the stick. Twisted paper leaves the fingers at a slant and bends under the weight of the ball. */
    static Vec3 point(Player p,boolean main,Novelty.Type type,double s,float partial) {
        boolean senko=type==SENKO;
        Vec3 grip=grip(p,main,partial);
        Vec3 tip=senko?reach(p,main,partial,.80,.09,.33):reach(p,main,partial,.98,.13,.02);
        double bend=senko?.045:0;
        Vec3 mid=grip.lerp(tip,.5).add(0,bend,0);
        if(s<0) return grip.add(mid.subtract(grip).scale(2*s));
        double now=(MC.level.getGameTime()%100000+partial)/20.;
        Vec3 q=grip.scale((1-s)*(1-s)).add(mid.scale(2*s*(1-s))).add(tip.scale(s*s));
        return senko?q.add(.004*s*Math.sin(now*2.1),0,.004*s*Math.cos(now*1.7)):q;
    }
    /** Light thrown back on the paper and the hand. */
    static double heat(Novelty.Type type,double age) {
        if(type!=SENKO) return Math.min(1,age*4)*Math.clamp((9.4-age)*2.5,0,1)*(.85+.15*Math.sin(age*47)*Math.sin(age*31));
        int stage=Novelty.stage((int)(age*20));
        return Math.min(1,age)*(stage==0?.45:stage==1?.8+.12*Math.sin(age*41):stage==2?.55:.32)*(age<FALL?1:0);
    }

    // ---- the fire ----

    static void draw(float partial) {
        for(var e:embers) e.draw((ticks-e.start+partial)/20.);
        for(var p:MC.level.players()) {
            var type=lit(p);
            if(type==null || p.position().distanceToSqr(eye)>64*64) continue;
            double age=age(p,partial),s=front(type,age);
            Vec3 tip=point(p,main(p),type,s,partial);
            if(type==SENKO) { if(age<FALL) senko(tip,age,p.getId()); else wisp(tip,age,.16*Math.min(1,(age-FALL)*4)); }
            else stream(tip,tip.subtract(point(p,main(p),type,s-.1,partial)).normalize(),age,type==RAINBOW,p.getId());
        }
    }

    static double hash(int seed,int i) {
        long x=(seed*0x632be5abL^i)*0x9e3779b97f4a7c15L;
        x=(x^(x>>>29))*0xbf58476d1ce4e5b9L;
        return ((x^(x>>>32))>>>11)*0x1.0p-53;
    }
    private static Vec3 any(int seed,int i) {
        double y=2*hash(seed,i)-1,a=hash(seed,i+1)*Math.TAU,r=Math.sqrt(1-y*y);
        return new Vec3(Math.cos(a)*r,y,Math.sin(a)*r);
    }

    /**
     * Senko-hanabi. Droplets leave a molten ball one by one and burst in flight, and their pieces burst again.
     * Bud and peony: single, separate sparks. Pine needles: dense branching. Willow: long drooping threads.
     * Falling chrysanthemum: short unbranched petals, until only the ball is left.
     */
    private static void senko(Vec3 tip,double t,int id) {
        int stage=Novelty.stage((int)(t*20));
        double wake=Math.min(1,t/1.2),last=Math.clamp((FALL-t)/(FALL-QUIET),0,1);
        double size=(.0085+.0065*Math.min(1,t/3.5))*(1+.06*Math.sin(t*23)*Math.sin(t*9));
        // It swells and hangs by a thinning neck just before it lets go.
        double slip=t>QUIET-.8?Math.pow((t-QUIET+.8)/(FALL-QUIET+.8),3)*.022:0;
        Vec3 ball=tip.add(0,-size*.8-slip,0);
        if(slip>.002) stroke(tip,ball,.0035,0xff7a30,.8);
        int body=stage==3?Star.blend(0xff9a45,0xe04a16,1-last*.7):0xff9440;
        double dim=.62+.38*last;
        spark(ball,size*1.7,body,wake*dim);
        spark(ball,size*1.25,body,wake*dim);
        spark(ball.add(0,size*.15,0),size*.75,0xffdf9c,wake*dim*(.75+.25*Math.sin(t*17)));
        spark(ball,size*7,0xff6a26,.20*wake*dim);
        if(t<1.3 || t>QUIET) return;
        spark(ball,.24,0xff8b3a,.10*(stage==1?1.4:stage==3?.5:.9));
        int slots=switch(stage) { case 0 -> 4;case 1 -> 26;case 2 -> 15;default -> 7; };
        double period=stage==0?.42:stage==1?.25:stage==2?.40:.55;
        // Each stage fades into the next one.
        double[] turns={1.3,95/20.,243/20.,403/20.,QUIET};
        double into=(t-turns[stage])/(turns[stage+1]-turns[stage]);
        double busy=stage==0?.35+.65*into:stage==1?Math.min(1,.45+into*2):stage==2?1-.4*into:1-.75*into;
        for(int i=0;i<slots;i++) {
            double clock=t/period+hash(id,i+7000);
            int turn=(int)Math.floor(clock),seed=id*31+i*977+turn*7717;
            double age=(clock-turn)*period;
            if(hash(seed,1)>busy) continue;
            Vec3 d=any(seed,2);
            if(stage==2) d=d.add(0,-.25,0).normalize();
            double reach=(stage==0?.075:stage==1?.082:stage==2?.115:.058)*(.55+.75*hash(seed,4));
            branch(ball.add(d.scale(size)),d,reach,age,stage==1?3:stage==0?2:stage==2?1:0,stage,seed);
        }
    }
    /** One droplet's flight. The eye keeps the whole trace for a moment, so it fades instead of moving. */
    private static void branch(Vec3 from,Vec3 dir,double reach,double age,int more,int stage,int seed) {
        double pass=stage==2?.085:.034,keep=stage==2?.13:.075;
        if(age<0) return;
        double done=Math.min(1,age/pass),fade=age<pass?1:1-(age-pass)/keep;
        if(fade>0) {
            int warm=stage==2?0xffb257:stage==3?0xffa243:0xffd491;
            double sag=stage==2?.045:stage==3?.02:.004,wide=.0016+.0007*more;
            Vec3 q=from;
            int parts=stage==2 || stage==3?5:2;
            for(int i=1;i<=parts;i++) {
                double s=done*i/parts;
                Vec3 p=from.add(dir.scale(reach*s)).add(0,-sag*s*s,0);
                double a=fade*(stage==3?.8:1);
                ribbon(q,p,wide,Star.blend(WHITE,warm,s),a*(1-.35*(i-1)/parts),warm,a*(1-.35*i/parts));
                q=p;
            }
            if(age<pass+.02) spark(q,.0042,WHITE,.9);
        }
        if(age<pass || more==0) return;
        Vec3 end=from.add(dir.scale(reach)).add(0,stage==2?-.045:-.004,0);
        if(age<pass+.05) spark(end,.011,0xffcf86,.75*(1-(age-pass)/.05));
        // Fragments fly off in any direction, each step shorter than the one before.
        int count=stage==2?2:3+(int)(hash(seed,9)*3);
        for(int k=0;k<count;k++) {
            Vec3 d=dir.scale(.45).add(any(seed,20+k*3)).normalize();
            branch(end,d,reach*(.42+.3*hash(seed,22+k*3)),age-pass,more-1,stage==2?1:stage,seed*13+k*101+5);
        }
    }

    /** Susuki: a jet of sparks that arches over like a plume of silver grass. */
    private static void stream(Vec3 tip,Vec3 dir,double t,boolean rainbow,int id) {
        double power=heat(rainbow?RAINBOW:SUSUKI,t);
        if(t>9.1) wisp(tip,t,.2);
        if(power<=0) return;
        int now=rainbow?SparkShow.RAIN[Math.floorMod((int)(t*.7),5)]:0xffd998;
        spark(tip,.03,WHITE,power);
        spark(tip,.085,now,.75*power);
        spark(tip.add(dir.scale(.2)),.42,now,.16*power);
        for(int k=0;k<2;k++) {
            Vec3 end=tip.add(dir.scale(.20+.05*Math.sin(t*31+k*2))).add(0,.012*Math.sin(t*23+k),0);
            ribbon(tip,end,.024,WHITE,.65*power,now,0);
        }
        final double life=.62;
        for(int i=0;i<230;i++) {
            double clock=t/life+hash(id,i);
            int turn=(int)Math.floor(clock),seed=id*17+i*613+turn*4099;
            double span=life*(.35+.65*hash(seed,1)),age=(clock-turn)*life,born=t-age;
            if(age>span || born<.15) continue;
            double strength=heat(rainbow?RAINBOW:SUSUKI,born);
            if(strength<.05) continue;
            Vec3 v=dir.scale((1.9+2.5*hash(seed,2))*(.5+.5*strength)).add(any(seed,3).scale(.62*Math.sqrt(hash(seed,5))));
            Vec3 p=fly(tip,v,age),q=fly(tip,v,Math.max(0,age-.022));
            double f=age/span;
            int color=rainbow?SparkShow.RAIN[Math.floorMod((int)(born*.7),5)]:hash(seed,6)<.35?WHITE:0xffc670;
            stroke(q,p,.0026+.002*hash(seed,7),Star.blend(color,rainbow?color:0xff7a2a,f*f),(1-f*f)*power);
            // Iron filings split at the end of their flight.
            if(i%4==0 && f>.8) for(int k=0;k<4;k++)
                ribbon(p,p.add(any(seed,30+k*2).scale(.045*(f-.8)*5)),.0018,0xffe2ae,.8*(1-f)*5*power,color,0);
        }
    }
    private static Vec3 fly(Vec3 tip,Vec3 v,double age) {
        double run=-Math.expm1(-1.9*age)/1.9;
        return tip.add(v.scale(run)).add(0,-2.6*age*age,0);
    }
}
