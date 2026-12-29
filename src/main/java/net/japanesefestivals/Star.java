package net.japanesefestivals;

import net.minecraft.util.FastColor;
import net.minecraft.world.phys.Vec3;
import static net.japanesefestivals.Sky.*;

/**
 * One burning star. Its path and every ember are functions of time, so the picture does not depend on frame rate.
 * Air resistance grows with the square of speed: a star leaves the break fast, then almost hangs in the air.
 */
final class Star {
    enum End { PLAIN, FLASH, CRACKLE, BLINK }
    // A tubed insert advances while its side jet turns it.
    record Spin(Vec3 u,Vec3 w,double phase,double rate,double radius) {
        Vec3 offset(double t) {
            double a=phase+rate*t+1.7*Math.sin(3.1*t+phase);
            double r=radius*(1-Math.exp(-5*t))*(1+.55*Math.sin(4.3*t+2*phase));
            return u.scale(Math.cos(a)*r).add(w.scale(Math.sin(a)*r));
        }
    }

    static final int CHARCOAL=0xff9440;
    Vec3 v,push=Vec3.ZERO;
    double life,size=1,snap=5,ignition,drift,sink=3.1,wane=.1,pushAt,glow=1;
    // Colour changes from "color" to "tip" when the inner layer of composition catches.
    double turn=1e9;
    int color,tip,salt;
    // Embers: seconds they stay lit, when the star stops shedding them, width and colour.
    double tail,tailEnd=1e9,width=1;
    int ember=CHARCOAL;
    Spin spin;
    End end=End.PLAIN;

    Star(Vec3 v,double life,int color,int salt) {
        this.v=v;
        this.life=life;
        this.color=tip=color;
        this.salt=salt;
    }

    /** Initial velocity that carries a star "reach" blocks in its lifetime. */
    static double muzzle(double reach,double snap,double life) { return reach*snap/Math.log1p(snap*life); }

    Star snap(double value) { snap=value;return this; }
    Star size(double value) { size=value;return this; }
    Star sink(double value) { sink=value;return this; }
    Star wane(double value) { wane=value;return this; }
    Star drift(double value) { drift=value;return this; }
    Star ignite(double value) { ignition=value;return this; }
    Star end(End value) { end=value;return this; }
    Star spin(Spin value) { spin=value;return this; }
    Star tail(double seconds,int color,double width) { tail=seconds;ember=color;this.width=width;return this; }
    Star turn(double when,int to) { turn=when;tip=to;return this; }
    /** A dim charcoal layer that sheds embers until the coloured tip lights. */
    Star hiki(double when,int to) { glow=.62;tailEnd=when;return turn(when,to); }
    Star push(Vec3 velocity,double when) { push=velocity;pushAt=when;return this; }

    void scale(double k) {
        v=v.scale(k);
        push=push.scale(Math.pow(k,.8));
        sink*=Math.pow(k,.75);
        size*=Math.sqrt(k);
        width*=Math.pow(k,.12);
    }

    double expires() { return life+tail; }

    Vec3 at(Vec3 center,double t) {
        double travel=Math.log1p(snap*t)/snap;
        double lag=t+Math.expm1(-1.7*t)/1.7;
        double settle=sink/3.1;
        double fall=sink*(t+settle*Math.expm1(-t/settle));
        double x=center.x+v.x*travel+(1.05+drift)*lag;
        double y=center.y+v.y*travel-fall;
        double z=center.z+v.z*travel+drift*.7*lag;
        if(t>pushAt && push!=Vec3.ZERO) {
            double u=t-pushAt,run=u+Math.expm1(-5*u)/5;
            x+=push.x*run;y+=push.y*run;z+=push.z*run;
        }
        var p=new Vec3(x,y,z);
        return spin==null?p:p.add(spin.offset(t));
    }

    private double random(int index) {
        int x=salt+index*0x9e3779b9;
        x=(x^(x>>>16))*0x7feb352d;
        x=(x^(x>>>15))*0x846ca68b;
        return ((x^(x>>>16))>>>8)*0x1.0p-24;
    }

    static int blend(int from,int to,double f) {
        return f<=0?from:f>=1?to:FastColor.ARGB32.lerp((float)f,0xff000000|from,0xff000000|to)&0xffffff;
    }
    int hue(double t) { return blend(color,tip,(t-turn)/.11); }

    /** Embers cool from yellow-white through their own colour to a dull red. */
    static int cool(int ember,double f) {
        return f<.16?blend(blend(ember,WHITE,.5),ember,f/.16):blend(ember,0xa8360c,(f-.16)*.95);
    }

    // An ember keeps a little of the star's speed, then drifts down on the wind.
    private Vec3 ember(Vec3 center,double release,double age,double kick) {
        double coast=-Math.expm1(-5.5*age)/5.5,still=age-coast;
        double carry=kick*coast/(1+snap*release);
        var p=at(center,release);
        double x=p.x+v.x*carry+1.25*still,y=p.y+v.y*carry-1.35*still,z=p.z+v.z*carry+.4*drift*still;
        if(spin!=null) {
            Vec3 jet=spin.offset(release).subtract(spin.offset(release+.012));
            x+=jet.x*coast*52;y+=jet.y*coast*52;z+=jet.z*coast*52;
        }
        return new Vec3(x,y,z);
    }

    void draw(Vec3 center,double t) {
        if(t<ignition || t>life+tail) return;
        if(tail>0) shed(center,t);
        if(t>=life) return;
        Vec3 head=at(center,t);
        double burn=Math.min(1,(t-ignition)*34)*Math.min(1,(life-t)/(wane*life));
        burn*=.83+.17*random((int)(t*31));
        // The eye keeps the last few hundredths of a second as one short stroke.
        Vec3 past=at(center,Math.max(ignition,t-.024));
        double lit=t<turn?glow:Math.min(1,glow+(t-turn)*9);
        int c=hue(t);
        if(end==End.BLINK && t>life*.4 && random((int)(t*13+salt%7))<.62) burn*=.07;
        if(end==End.FLASH && t>life-.34) {
            double f=(life-t)/.34;
            c=0xfff6ec;
            lit=1;
            burn=Math.sin(Math.PI*f)*1.4*(.6+.4*random((int)(t*60)));
        }
        burn=Math.min(1,burn*lit);
        stroke(past,head,.46*size,blend(c,WHITE,.7*lit),burn);
        stroke(past,head,1.25*size,c,burn*.92);
        spark(head,5.2*size,c,burn*.17);
        if(end==End.CRACKLE && t>life-.7) for(int i=0;i<3;i++) {
            int step=(int)(t*25)*8+i;
            if(random(step)>.42) continue;
            Vec3 pop=head.add((random(step+1)-.5)*3.2,(random(step+2)-.5)*3.2,(random(step+3)-.5)*3.2);
            spark(pop,.42*size,0xffe7bd,.95);
            spark(pop,1.5*size,0xffc98a,.16);
        }
    }

    private void shed(Vec3 center,double t) {
        double stop=Math.min(Math.min(t,life),tailEnd);
        // Embers crowd together into a line close to the star.
        int parts=detail<.6?7:13;
        double step=tail/parts;
        int first=Math.max(0,(int)Math.ceil((t-tail-ignition)/step)),last=(int)((stop-ignition)/step);
        Vec3 q=null;
        double before=0;
        int tone=0;
        for(int i=last+1;i>=first;i--) {
            double release=Math.min(stop,ignition+i*step),age=t-release,f=age/tail;
            if(f>1) break;
            double energy=Math.pow(1-f,1.35)*(.5+.5*random(i*3))*Math.min(1,.25+(release-ignition)*5)
                *Math.min(1,.2+(life-release)*3);
            Vec3 p=ember(center,release,age,.30);
            int c=cool(ember,f);
            if(q!=null) ribbon(p,q,width*size*(.17+.2*f),c,energy*.86,tone,before*.86);
            q=p;before=energy;tone=c;
        }
        // Stray sparks leave the line. They keep the trail from looking drawn.
        double interval=.034/(detail*Math.sqrt(width));
        first=Math.max(0,(int)((t-tail-ignition)/interval));
        last=(int)((stop-ignition)/interval);
        for(int i=first;i<=last;i++) {
            int k=i*6+101;
            double release=ignition+(i+random(k))*interval,age=t-release;
            double span=tail*(.25+.95*random(k+1)*random(k+2));
            if(age<0 || age>=span || release>=stop) continue;
            double f=age/span,out=-Math.expm1(-4*age)/4*(.8+1.5*width);
            Vec3 p=ember(center,release,age,.12+.4*random(k+3)).add((random(k+3)-.5)*out*2,(random(k+4)-.5)*out*2,(random(k+5)-.5)*out*2);
            double energy=(1-f)*(.55+.45*Math.sin(age*(19+30*random(k))+k));
            spark(p,size*(.11+.15*random(k+1)),cool(ember,f*.9),energy);
        }
    }
}
