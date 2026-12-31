package net.japanesefestivals;

import net.minecraft.util.*;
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
    // How far uneven burning turns the star off its line, and how widely its embers scatter.
    double bend,scatter=1;
    private Vec3 veer;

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
    Star bend(double value) { bend=value;return this; }
    Star scatter(double value) { scatter=value;return this; }
    Star push(Vec3 velocity,double when) { push=velocity;pushAt=when;return this; }

    void scale(double k) {
        v=v.scale(k);
        push=push.scale(Math.pow(k,.8));
        sink*=Math.pow(k,.75);
        size*=Math.sqrt(k);
        width*=Math.pow(k,.12);
        scatter*=Math.pow(k,.7);
        veer=null;
        path=null;
    }

    double expires() { return life+tail; }

    Vec3 at(Vec3 center,double t) {
        double[] p=new double[3];
        smooth(t,p,0);
        var plain=new Vec3(center.x+p[0],center.y+p[1],center.z+p[2]);
        return spin==null?plain:plain.add(spin.offset(t));
    }
    /** The path from the break, without the whirling of a tubed insert. */
    private void smooth(double t,double[] out,int at) {
        double travel=Math.log1p(snap*t)/snap;
        double lag=t+Math.expm1(-1.7*t)/1.7;
        double settle=sink/3.1;
        double fall=sink*(t+settle*Math.expm1(-t/settle));
        double x=v.x*travel+(1.05+drift)*lag;
        double y=v.y*travel-fall;
        double z=v.z*travel+drift*.7*lag;
        if(t>pushAt && push!=Vec3.ZERO) {
            double u=t-pushAt,run=u+Math.expm1(-5*u)/5;
            x+=push.x*run;y+=push.y*run;z+=push.z*run;
        }
        if(bend>0) {
            if(veer==null) veer=new Vec3(random(-3)+random(-4)-1,random(-5)+random(-6)-1,random(-7)+random(-8)-1).scale(.42*bend*v.length()/snap);
            // A star burns away unevenly and tumbles. The air stops the sideways motion as well.
            double turned=1.7*(1-(1+1.25*t)*Math.exp(-1.25*t)),sway=.05*t/(1+t);
            x+=veer.x*turned+veer.y*sway*Math.sin(4.1*t+salt%7);
            y+=veer.y*turned+veer.z*sway*Math.sin(3.7*t+salt%5);
            z+=veer.z*turned+veer.x*sway*Math.sin(4.6*t+salt%3);
        }
        out[at]=x;out[at+1]=y;out[at+2]=z;
    }

    // The path never changes, so it is worked out once. The samples lie close together after the break, where the star is fast.
    private double[] path;
    private int points;
    private void trace() {
        points=40+(int)(8*life);
        path=new double[3*(points+2)];
        for(int i=0;i<points+2;i++) {
            double f=(double)i/points;
            smooth(life*f*f,path,3*i);
        }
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

    void draw(Brush b,Vec3 center,double t) {
        if(t<ignition || t>life+tail) return;
        if(tail>0) shed(b,center,t);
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
        b.stroke(past,head,.46*size,blend(c,WHITE,.7*lit),burn);
        b.stroke(past,head,1.25*size,c,burn*.92);
        b.spark(head,(tail>.6?4:5.2)*size,c,burn*(tail>.6?.13:.17));
        if(end==End.CRACKLE && t>life-.7) for(int i=0;i<3;i++) {
            int step=(int)(t*25)*8+i;
            if(random(step)>.42) continue;
            Vec3 pop=head.add((random(step+1)-.5)*3.2,(random(step+2)-.5)*3.2,(random(step+3)-.5)*3.2);
            b.spark(pop,.42*size,0xffe7bd,.95);
            b.spark(pop,1.5*size,0xffc98a,.16);
        }
    }

    /** Radius of the ember cloud: a thread at the star that swells like smoke as the embers slow down and mix with the air. */
    private double breadth(double age) { return scatter*(.06+1.05*Math.sqrt(width)*Math.sqrt(age*Math.sqrt(age))); }

    /** Farther away than this, neighbouring embers fall on the same pixel. */
    private static final double FINE=170;
    /**
     * The tail is a cloud of separate embers. Each one leaves with a little of the star's speed, is stopped by the air,
     * then sinks on the wind and in the eddies behind the star, so that the tail bends, swells and breaks up as it ages.
     */
    private void shed(Brush b,Vec3 center,double t) {
        double stop=Math.min(Math.min(t,life),tailEnd);
        if(path==null) trace();
        double share=detail;
        // A faint haze joins the embers that are too small to be seen one by one.
        int parts=share<.6?7:10;
        double step=tail*.8/parts;
        int first=Math.max(0,(int)Math.ceil((t-tail*.8-ignition)/step)),last=(int)((stop-ignition)/step);
        boolean joined=false;
        double before=0,qx=0,qy=0,qz=0;
        int tone=0;
        for(int i=last+1;i>=first;i--) {
            double release=Math.min(stop,ignition+i*step),age=t-release,f=age/(tail*.8);
            if(f>1) break;
            double energy=Math.pow(1-f,1.6)*(.6+.4*random(i*3))*Math.min(1,.25+(release-ignition)*5)*Math.min(1,.2+(life-release)*3);
            double wide=breadth(age);
            place(b,center,release,age,.28,wide);
            int c=cool(ember,f);
            // The same light over a wider band is dimmer.
            energy*=(.52+.75*(1-Math.min(1,share)))/(.55+wide);
            if(joined) b.ribbon(b.x,b.y,b.z,qx,qy,qz,wide*1.1,c,Math.min(.5,energy),tone,Math.min(.5,before));
            joined=true;
            qx=b.x;qy=b.y;qz=b.z;before=energy;tone=c;
        }
        // Fewer, coarser grains and more haze keep the tails whole when many shells burn at once.
        double coarse=1/Math.sqrt(Math.sqrt(share));
        double interval=Math.max(.0085,tail/100)/(share*Math.min(1.3,Math.sqrt(width)));
        // Embers too far away to be told apart are drawn once for several, with the light of all of them.
        double dx=center.x-Brush.eyeX,dy=center.y-Brush.eyeY,dz=center.z-Brush.eyeZ,many=Math.clamp(Math.sqrt(dx*dx+dy*dy+dz*dz)/FINE,1,2.5);
        interval*=many;
        first=Math.max(0,(int)((t-tail-ignition)/interval));
        last=(int)((stop-ignition)/interval);
        for(int i=first;i<=last;i++) {
            int k=i*8+101;
            double release=ignition+(i+random(k))*interval,age=t-release;
            if(age<0 || release>=stop) continue;
            // Most grains are dust and die at once. A few coarse ones make the far end of the tail.
            double span=tail*(.14+.86*random(k+1));
            if(age>=span) continue;
            double f=age/span,energy=Math.sqrt(1-f)*(.7+.3*Mth.sin((float)(age*(17+34*random(k+6))+k%64)));
            double r=breadth(age),h=2*random(k+3)-1,flat=Math.sqrt(1-h*h)*r;
            float turn=(float)(random(k+2)*Math.TAU);
            double away=.25+.95*random(k+4),thick=random(k+7);
            place(b,center,release,age,.10+.42*random(k+5),r);
            int c=f<.10?blend(WHITE,ember,.35+f*6.5):cool(ember,.16+.56*(f-.10));
            b.mote(b.x+Mth.cos(turn)*flat*away,b.y+h*r*away,b.z+Mth.sin(turn)*flat*away,size*coarse*(.13+.17*thick*thick+.03*width),c,energy,many);
        }
    }

    /** Where an ember has got to. Written to the brush, because this runs tens of thousands of times a frame. */
    private void place(Brush b,Vec3 center,double release,double age,double kick,double breadth) {
        double coast=(1-Math.exp(-5.5*age))/5.5,still=age-coast;
        double carry=kick*coast/(1+snap*release);
        double at=Math.min(points*Math.sqrt(Math.max(0,release)/life),points+.999);
        int n=(int)at,m=3*n;
        // The samples follow the square of the index, so the way between two of them is measured in time.
        double low=(double)n/points,high=(n+1.)/points,part=(release/life-low*low)/(high*high-low*low);
        double x=center.x+path[m]+(path[m+3]-path[m])*part,y=center.y+path[m+1]+(path[m+4]-path[m+1])*part,z=center.z+path[m+2]+(path[m+5]-path[m+2])*part;
        // Neighbouring embers share an eddy, so the tail waves as a whole instead of only getting fuzzy.
        double eddy=.38*breadth*Math.min(1,age*3),phase=release*2.7+salt%11;
        b.x=x+v.x*carry+1.25*still+eddy*Mth.sin((float)phase);
        b.y=y+v.y*carry-Math.min(1.9,.27*sink)*still+eddy*Mth.sin((float)(1.31*phase+2));
        b.z=z+v.z*carry+.4*drift*still+eddy*Mth.cos((float)(.87*phase));
        if(spin!=null) {
            // Whirling is too quick for the samples.
            Vec3 whirl=spin.offset(release),jet=whirl.subtract(spin.offset(release+.012));
            b.x+=whirl.x+jet.x*coast*52;b.y+=whirl.y+jet.y*coast*52;b.z+=whirl.z+jet.z*coast*52;
        }
    }
}
