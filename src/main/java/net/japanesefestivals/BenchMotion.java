package net.japanesefestivals;

import net.minecraft.world.phys.Vec3;
import static java.lang.Math.*;
import static net.japanesefestivals.BenchWork.Stage.*;

/** In sixteenths of a block, with +Z facing the worker. Both hands follow the same props. */
final class BenchMotion {
    final BenchWork.Stage stage;
    final double t,shake,slide,lift,close,wrap,reach,press;
    final Vec3 scoop,left,right;
    static double ease(double x) { x=clamp(x,0,1); return x*x*(3-2*x); }

    BenchMotion(BenchWork work,float partial) {
        this(work.stage,work.getLevel().getGameTime()-work.start+partial);
    }

    BenchMotion(BenchWork.Stage stage,double age) {
        this.stage=stage;
        t=stage==EMPTY || age<0?1:clamp(age/stage.ticks,0,1);
        reach=ease(age/3)*ease((stage.ticks+4-age)/5);
        double wave=sin(PI*t);
        boolean rolling=stage==ROLLED || stage==READY;
        shake=rolling?.69*wave*sin(2*TAU*t):0;
        slide=rolling?.48*wave*cos(2*TAU*t):0;
        lift=rolling?.65*wave:0;
        close=stage==OPEN?0:stage==JOINED?ease(t):1;
        wrap=stage==HALF?ease(t)/2:stage==FINISHED?.5+.5*ease(t):0;
        press=stage==PRESSED?ease(t/.46)*ease((1-t)/.36):0;
        double travel=ease((t-.32)/.64);
        scoop=new Vec3(-1.4+5*travel,1.46+4.12*travel,1.9-2.6*sin(t*PI));
        Vec3 l=new Vec3(-4.3,2.1,1.55),r=new Vec3(1.1,2.7+2.8*(1-wave),1.4);
        switch(stage) {
            case ROLLED,READY -> {
                l=new Vec3(-5.6+shake,1.65+lift,slide+2.4);
                r=new Vec3(5.6+shake,1.65+lift,slide+2.4);
            }
            case SCOOP_ONE,SCOOP_TWO,SCOOP_THREE -> r=scoop.add(1.1,.38,3.25);
            case PRESSED -> {
                r=new Vec3(1.72,7.55-press*3.45,.95);
            }
            case FIRST,SECOND,PACKED -> r=new Vec3(4.8-3.65*wave,6.7-1.22*wave,1.2);
            case JOINED -> {
                l=new Vec3(-5*(1-close)-2.2,2.9+3*close+3.5*sin(PI*close),1.3);
                r=new Vec3(3.65,4.38,1.48);
            }
            case HALF,FINISHED -> {
                double a=PI*(wrap-.5);
                l=new Vec3(-3.5,4.3-.8*sin(a),1.6);
                r=new Vec3(1.7+3*cos(a),5.3+2.9*sin(a),2.4);
            }
            default -> {}
        }
        left=l;
        right=r;
    }
}
